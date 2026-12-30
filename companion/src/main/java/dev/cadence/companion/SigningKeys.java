package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import dev.cadence.copy.PlayerApp;

import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Date;
import javax.security.auth.x500.X500Principal;

/** Local, non-exportable Android signing identity. No credentials from any streaming service. */
final class SigningKeys {
    private static final String PROVIDER = "AndroidKeyStore";
    final PrivateKey key;
    final X509Certificate cert;

    private static KeyStore store() throws Exception {
        KeyStore store = KeyStore.getInstance(PROVIDER);
        store.load(null);
        return store;
    }

    static String current(PlayerApp app) {
        try {
            KeyStore known = store();
            java.security.cert.Certificate cert = known.getCertificate(app.copy);
            return cert == null ? "" : PlayerApp.fingerprint(cert.getEncoded());
        } catch (Exception e) {
            return "";
        }
    }

    SigningKeys(PlayerApp app) throws Exception {
        KeyStore s = store();
        if (!s.containsAlias(app.copy)) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, PROVIDER);
            generator.initialize(new KeyGenParameterSpec.Builder(app.copy,
                    KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(2048)
                    .setCertificateSubject(new X500Principal("CN=Raccord Local " + app.name()))
                    .setCertificateNotAfter(new Date(System.currentTimeMillis() + 10000L * 86400000L))
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .build());
            generator.generateKeyPair();
        }
        key = (PrivateKey) s.getKey(app.copy, null);
        cert = (X509Certificate) s.getCertificate(app.copy);
        if (key == null || cert == null) throw new java.security.KeyStoreException(tr("Local key unavailable."));
    }
}
