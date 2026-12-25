/*
 * SPDX-FileCopyrightText: 2024 Paranoid Android
 * SPDX-FileCopyrightText: 2025 Neoteric OS
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.internal.util.neoteric;

import android.app.ActivityThread;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.security.KeyChain;
import android.security.keystore.KeyProperties;
import android.system.keystore2.KeyEntryResponse;
import android.util.Base64;
import android.util.Log;

import com.android.internal.org.bouncycastle.asn1.ASN1Boolean;
import com.android.internal.org.bouncycastle.asn1.ASN1Encodable;
import com.android.internal.org.bouncycastle.asn1.ASN1EncodableVector;
import com.android.internal.org.bouncycastle.asn1.ASN1Enumerated;
import com.android.internal.org.bouncycastle.asn1.ASN1Integer;
import com.android.internal.org.bouncycastle.asn1.ASN1ObjectIdentifier;
import com.android.internal.org.bouncycastle.asn1.ASN1OctetString;
import com.android.internal.org.bouncycastle.asn1.ASN1Sequence;
import com.android.internal.org.bouncycastle.asn1.ASN1Set;
import com.android.internal.org.bouncycastle.asn1.ASN1TaggedObject;
import com.android.internal.org.bouncycastle.asn1.DEROctetString;
import com.android.internal.org.bouncycastle.asn1.DERSequence;
import com.android.internal.org.bouncycastle.asn1.DERTaggedObject;
import com.android.internal.org.bouncycastle.asn1.x509.Extension;
import com.android.internal.org.bouncycastle.cert.X509CertificateHolder;
import com.android.internal.org.bouncycastle.cert.X509v3CertificateBuilder;
import com.android.internal.org.bouncycastle.operator.ContentSigner;
import com.android.internal.org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import com.android.internal.util.PropImitationHooks;

import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * @hide
 */
public class KeyboxImitationHooks {

    private static final String TAG = "KeyboxImitationHooks";
    private static final boolean DEBUG = Log.isLoggable(TAG, Log.DEBUG);

    private static final ASN1ObjectIdentifier KEY_ATTESTATION_OID = new ASN1ObjectIdentifier(
            "1.3.6.1.4.1.11129.2.1.17");
    private static final ASN1ObjectIdentifier AUTHORITY_KEY_IDENTIFIER_OID = new ASN1ObjectIdentifier(
            "2.5.29.35");
    private static final int TAG_PURPOSE = 1;
    private static final int KEY_PURPOSE_ATTEST_KEY = 7;

    public static KeyEntryResponse onGetKeyEntry(KeyEntryResponse response) {
        if (response == null || response.metadata == null) return response;

        try {
            if (response.metadata.certificate == null) {
                Log.e(TAG, "Certificate is null, skipping modification");
                return response;
            }

            X509Certificate certificate = KeyChain.toCertificate(response.metadata.certificate);
            if (certificate.getExtensionValue(KEY_ATTESTATION_OID.getId()) == null) {
                Log.e(TAG, "Key attestation OID not found, skipping modification");
                return response;
            }

            // A leaf attested by a caller-supplied app attestation key (PURPOSE_ATTEST_KEY /
            // setAttestKeyAlias) has no certificate chain of its own: KeyMint returns only the
            // leaf, which is signed by the app's attestation key. Keep its original issuer so it
            // still belongs to that app attestation key, and sign the rewritten leaf with the
            // keybox key. The app attestation key's rewritten certificate is given the matching
            // keybox public key below, so leaf -> app attest key -> keybox chain stays valid.
            boolean appAttestedLeaf = response.metadata.certificateChain == null
                    || response.metadata.certificateChain.length == 0;

            String leafKeyAlgorithm = certificate.getPublicKey().getAlgorithm();
            String keyboxAlgorithm = resolveKeyboxAlgorithm(leafKeyAlgorithm);
            if (keyboxAlgorithm == null) {
                dlog("Key attestation spoofing is disabled because no keybox is defined to spoof");
                return response;
            }
            if (!leafKeyAlgorithm.equalsIgnoreCase(keyboxAlgorithm)) {
                dlog("Signing " + leafKeyAlgorithm + " leaf with " + keyboxAlgorithm + " keybox");
            }

            byte[] modifiedCert = modifyLeafCertificate(certificate, keyboxAlgorithm,
                    appAttestedLeaf);
            if (modifiedCert != null) {
                response.metadata.certificate = modifiedCert;
                if (!appAttestedLeaf) {
                    response.metadata.certificateChain =
                            KeyboxUtils.getCertificateChain(keyboxAlgorithm);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in onGetKeyEntry", e);
        }

        return response;
    }

    private static String resolveKeyboxAlgorithm(String leafKeyAlgorithm) {
        if (KeyProviderManager.isKeyboxAvailable(leafKeyAlgorithm)) {
            return leafKeyAlgorithm;
        }

        // X.509 allows a certificate with an RSA subject public key to be signed by
        // an EC issuer. Fall back to the EC keybox for RSA leaves when no RSA
        // keybox is configured; the leaf still keeps the app's RSA public key.
        if (KeyProperties.KEY_ALGORITHM_RSA.equalsIgnoreCase(leafKeyAlgorithm)
                && KeyProviderManager.isKeyboxAvailable(KeyProperties.KEY_ALGORITHM_EC)) {
            return KeyProperties.KEY_ALGORITHM_EC;
        }

        return null;
    }

    private static byte[] modifyLeafCertificate(X509Certificate leafCertificate,
            String keyboxAlgorithm, boolean appAttestedLeaf) throws Exception {
        X509CertificateHolder certificateHolder = new X509CertificateHolder(
                leafCertificate.getEncoded());
        Extension keyAttestationExtension = certificateHolder.getExtension(KEY_ATTESTATION_OID);
        ASN1Sequence keyAttestationSequence = ASN1Sequence.getInstance(
                keyAttestationExtension.getExtnValue().getOctets());
        ASN1Encodable[] keyAttestationEncodables = keyAttestationSequence.toArray();
        ASN1Sequence softwareEnforcedSequence = (ASN1Sequence) keyAttestationEncodables[6];
        ASN1Sequence teeEnforcedSequence = (ASN1Sequence) keyAttestationEncodables[7];
        List<ASN1TaggedObject> teeEnforcedList = new ArrayList<>();

        for (ASN1Encodable teeEnforcedEncodable : teeEnforcedSequence) {
            ASN1TaggedObject taggedObject = (ASN1TaggedObject) teeEnforcedEncodable;
            int tag = taggedObject.getTagNo();
            if (tag == 704 || tag == 705 || tag == 706 || tag == 718 || tag == 719) {
                continue;
            }
            teeEnforcedList.add(taggedObject);
        }

        // App attestation keys are CA certificates with PURPOSE_ATTEST_KEY. Rewritten children
        // are signed by the keybox key while keeping their issuer as the app attestation key
        // subject, so the rewritten app attestation key must also expose the keybox public key
        // for the leaf -> app attest key -> keybox chain to verify.
        boolean isAttestationKey = hasAttestationKeyPurpose(softwareEnforcedSequence)
                || hasAttestationKeyPurpose(teeEnforcedSequence)
                || leafCertificate.getBasicConstraints() >= 0;

        PrivateKey privateKey = KeyboxUtils.getPrivateKey(keyboxAlgorithm);
        X509CertificateHolder providerCertHolder = KeyboxUtils.getCertificateHolder(keyboxAlgorithm);

        X509v3CertificateBuilder certificateBuilder = new X509v3CertificateBuilder(
                appAttestedLeaf ? certificateHolder.getIssuer() : providerCertHolder.getSubject(),
                certificateHolder.getSerialNumber(),
                certificateHolder.getNotBefore(),
                certificateHolder.getNotAfter(),
                certificateHolder.getSubject(),
                isAttestationKey
                        ? providerCertHolder.getSubjectPublicKeyInfo()
                        : certificateHolder.getSubjectPublicKeyInfo()
        );

        // Choose a signature algorithm that matches the private key we are signing with.
        // Using the leaf's issuer signature algorithm (leafCertificate.getSigAlgName()) can
        // mismatch the key (e.g. RSA leaf signed by EC issuer, or software EC root signing RSA
        // keys), causing build(privateKey) to throw and abort the spoof.
        String signerAlg = privateKey.getAlgorithm();
        String sigAlg;
        switch (signerAlg) {
            case "RSA":
                sigAlg = "SHA256withRSA";
                break;
            case "EC":
            case "ECDSA":
                sigAlg = "SHA256withECDSA";
                break;
            default:
                sigAlg = leafCertificate.getSigAlgName();
                break;
        }
        ContentSigner contentSigner = new JcaContentSignerBuilder(sigAlg).build(privateKey);

        Context context = ActivityThread.currentApplication();
        if (context == null) {
            // Non-application processes cannot resolve settings or build a usable certificate.
            // Returning null causes onGetKeyEntry to skip modification entirely, leaving the
            // original (valid) certificate and chain untouched instead of producing a mismatch.
            Log.e(TAG, "Context is null in modifyLeafCertificate; skipping modification");
            return null;
        }
        SecureRandom secureRandom = new SecureRandom();

        // VBOOT_KEY / VBOOT_HASH are spoof settings. Ordinary apps cannot write
        // Settings.Secure (WRITE_SECURE_SETTINGS), and these values are never initialized
        // elsewhere in frameworks. If we cannot read/write them, fall back to random bytes
        // without aborting the whole spoof, otherwise every normal app would hit a
        // SecurityException and receive the real certificate.
        byte[] verifiedBootKey = readOrCreateSecureSetting(
                context, Settings.Secure.VBOOT_KEY, secureRandom);
        byte[] verifiedBootHash = readOrCreateSecureSetting(
                context, Settings.Secure.VBOOT_HASH, secureRandom);

        ASN1Encodable[] rootOfTrustEncodables = {
                new DEROctetString(verifiedBootKey),
                ASN1Boolean.TRUE,
                new ASN1Enumerated(0),
                new DEROctetString(verifiedBootHash)
        };

        ASN1Sequence newRootOfTrustSequence = new DERSequence(rootOfTrustEncodables);
        ASN1TaggedObject rootOfTrustTaggedObject = new DERTaggedObject(704, newRootOfTrustSequence);
        teeEnforcedList.add(rootOfTrustTaggedObject);
        teeEnforcedList.add(new DERTaggedObject(705,
                new ASN1Integer(getOsVersion())));
        teeEnforcedList.add(new DERTaggedObject(706,
                new ASN1Integer(getPatchLevel())));
        teeEnforcedList.add(new DERTaggedObject(718,
                new ASN1Integer(getPatchLevelLong())));
        teeEnforcedList.add(new DERTaggedObject(719,
                new ASN1Integer(getPatchLevelLong())));

        teeEnforcedList.sort(Comparator.comparingInt(ASN1TaggedObject::getTagNo));

        ASN1EncodableVector teeEnforcedVector = new ASN1EncodableVector();
        for (ASN1TaggedObject obj : teeEnforcedList) {
            teeEnforcedVector.add(obj);
        }

        ASN1Sequence newTeeEnforcedSequence = new DERSequence(teeEnforcedVector);
        keyAttestationEncodables[7] = newTeeEnforcedSequence;
        ASN1Sequence newKeyAttestationSequence = new DERSequence(keyAttestationEncodables);
        ASN1OctetString newKeyAttestationOctetString = new DEROctetString(
                newKeyAttestationSequence);
        Extension newKeyAttestationExtension = new Extension(KEY_ATTESTATION_OID, false,
                newKeyAttestationOctetString);

        certificateBuilder.addExtension(newKeyAttestationExtension);

        // Copy non-attestation extensions, but skip the AuthorityKeyIdentifier: it still points
        // to the original hardware CA's SubjectKeyIdentifier rather than the spoofed keybox
        // issuer's, which would break the issuer->subject signature chain.
        for (ASN1ObjectIdentifier extensionOID :
                certificateHolder.getExtensions().getExtensionOIDs()) {
            if (KEY_ATTESTATION_OID.getId().equals(extensionOID.getId())) continue;
            if (AUTHORITY_KEY_IDENTIFIER_OID.getId().equals(extensionOID.getId())) continue;
            certificateBuilder.addExtension(certificateHolder.getExtension(extensionOID));
        }

        return certificateBuilder.build(contentSigner).getEncoded();
    }

    private static boolean hasAttestationKeyPurpose(ASN1Sequence authorizationList) {
        if (authorizationList == null) {
            return false;
        }
        for (ASN1Encodable encodable : authorizationList) {
            if (!(encodable instanceof ASN1TaggedObject)) {
                continue;
            }
            ASN1TaggedObject taggedObject = (ASN1TaggedObject) encodable;
            if (taggedObject.getTagNo() != TAG_PURPOSE) {
                continue;
            }
            try {
                ASN1Encodable baseObject = taggedObject.getBaseObject();
                ASN1Encodable[] purposes;
                if (baseObject instanceof ASN1Set) {
                    purposes = ((ASN1Set) baseObject).toArray();
                } else if (baseObject instanceof ASN1Sequence) {
                    purposes = ((ASN1Sequence) baseObject).toArray();
                } else {
                    continue;
                }
                for (ASN1Encodable purpose : purposes) {
                    if (purpose instanceof ASN1Integer
                            && ((ASN1Integer) purpose).getValue().intValue()
                                    == KEY_PURPOSE_ATTEST_KEY) {
                        return true;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private static int getOsVersion() {
        String release = Build.VERSION.RELEASE;
        int major = 0, minor = 0, patch = 0;

        String[] parts = release.split("\\.");
        if (parts.length > 0) major = Integer.parseInt(parts[0]);
        if (parts.length > 1) minor = Integer.parseInt(parts[1]);
        if (parts.length > 2) patch = Integer.parseInt(parts[2]);

        return major * 10000 + minor * 100 + patch;
    }

    private static boolean isPlayIntegrityCall() {
        String packageName = ActivityThread.currentPackageName();
        String processName = ActivityThread.currentProcessName();

        if (packageName == null) {
            Context context = ActivityThread.currentApplication();
            if (context != null) {
                packageName = context.getPackageName();
            }
        }

        if ("com.google.android.gms".equals(packageName)
                || "com.android.vending".equals(packageName)
                || (processName != null && (processName.startsWith("com.google.android.gms")
                        || processName.startsWith("com.android.vending")))) {
            return true;
        }

        try {
            for (StackTraceElement elem : Thread.currentThread().getStackTrace()) {
                if (elem.getClassName().toLowerCase(Locale.ROOT).contains("droidguard")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}

        return false;
    }

    private static int getPatchLevel() {
        if (isPlayIntegrityCall()) {
            String patchLevel = PropImitationHooks.getCertifiedSecurityPatch();
            return convertPatchLevel(patchLevel != null ? patchLevel : Build.VERSION.SECURITY_PATCH,
                    false);
        } else {
            return convertPatchLevel(Build.VERSION.SECURITY_PATCH, false);
        }
    }

    private static int getPatchLevelLong() {
        if (isPlayIntegrityCall()) {
            String patchLevel = PropImitationHooks.getCertifiedSecurityPatch();
            return convertPatchLevel(patchLevel != null ? patchLevel : Build.VERSION.SECURITY_PATCH,
                    true);
        } else {
            return convertPatchLevel(Build.VERSION.SECURITY_PATCH, true);
        }
    }

    private static int convertPatchLevel(String patchLevel, boolean longFormat) {
        try {
            String[] parts = patchLevel.split("-");
            int year = Integer.parseInt(parts[0]);
            int month = Integer.parseInt(parts[1]);
            if (longFormat) {
                int day = parts.length > 2 ? Integer.parseInt(parts[2]) : 1;
                return year * 10000 + month * 100 + day;
            } else {
                return year * 100 + month;
            }
        } catch (Exception e) {
            Log.e(TAG, "Invalid patch level: " + patchLevel, e);
            // Return a well-formed 8-digit (longFormat) or 6-digit value instead of a
            // 6-digit value that is wrong for both schemas.
            return longFormat ? 20261001 : 202610;
        }
    }

    /**
     * Reads a secure setting value (base64-encoded). If it is absent, creates random bytes,
     * attempts to persist them (best-effort; ordinary apps lack WRITE_SECURE_SETTINGS), and
     * returns the random bytes. Never throws: any failure falls back to in-memory random bytes
     * so that spoofing is not aborted for normal apps.
     */
    private static byte[] readOrCreateSecureSetting(Context context, String settingName,
            SecureRandom secureRandom) {
        try {
            String value = Settings.Secure.getString(context.getContentResolver(), settingName);
            if (value != null && !value.isEmpty()) {
                return Base64.decode(value, Base64.NO_WRAP);
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to read secure setting " + settingName, e);
        }
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        try {
            String encoded = Base64.encodeToString(randomBytes, Base64.NO_WRAP);
            Settings.Secure.putString(context.getContentResolver(), settingName, encoded);
        } catch (Exception e) {
            Log.w(TAG, "Failed to write secure setting " + settingName, e);
        }
        return randomBytes;
    }

    private static void dlog(String msg) {
        if (DEBUG) Log.d(TAG, msg);
    }
}
