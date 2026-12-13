package in.routiq.modules.auth.infrastructure;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.EmailDomainPolicy;
import in.routiq.modules.auth.domain.TokenVerifier;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Verifies Firebase ID tokens using Firebase Admin SDK and enforces verified-email and domain rules.
 */
@Component
@ConditionalOnProperty(prefix = "routiq.auth.firebase", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FirebaseTokenVerifier implements TokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(FirebaseTokenVerifier.class);

    private final FirebaseAuth firebaseAuth;
    private final RoutiqProperties properties;

    public FirebaseTokenVerifier(RoutiqProperties properties) throws IOException {
        this.properties = properties;
        FirebaseApp app = initializeApp(properties.auth().firebase());
        this.firebaseAuth = FirebaseAuth.getInstance(app);
    }

    private FirebaseApp initializeApp(RoutiqProperties.Auth.Firebase config) throws IOException {
        if (!FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.getInstance();
        }
        GoogleCredentials credentials;
        if (config.serviceAccountJsonBase64() != null && !config.serviceAccountJsonBase64().isBlank()) {
            byte[] decoded = Base64.getDecoder().decode(config.serviceAccountJsonBase64().trim());
            credentials = GoogleCredentials.fromStream(new ByteArrayInputStream(decoded));
        } else {
            credentials = GoogleCredentials.getApplicationDefault();
        }
        FirebaseOptions options = FirebaseOptions.builder()
            .setCredentials(credentials)
            .setProjectId(config.projectId())
            .build();
        return FirebaseApp.initializeApp(options);
    }

    @Override
    public Optional<AuthenticatedStudent> verify(String bearerToken) {
        if (bearerToken == null || bearerToken.isBlank()) {
            return Optional.empty();
        }
        try {
            FirebaseToken decoded = firebaseAuth.verifyIdToken(bearerToken, true);
            if (!decoded.isEmailVerified()) {
                log.debug("Rejected Firebase token with unverified email for uid={}", decoded.getUid());
                return Optional.empty();
            }
            String email = decoded.getEmail();
            if (!EmailDomainPolicy.isAllowed(email, properties.auth().allowedEmailDomains())) {
                log.debug("Rejected Firebase token outside allowed university domains for uid={}", decoded.getUid());
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedStudent(decoded.getUid(), email, Set.of("STUDENT")));
        } catch (FirebaseAuthException ex) {
            log.debug("Firebase ID token verification failed: {}", ex.getAuthErrorCode());
            return Optional.empty();
        }
    }
}
