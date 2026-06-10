package com.studylock.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;

/**
 * Initializes Firebase Admin SDK.
 *
 * The service account JSON is stored as a base64-encoded environment variable
 * (FIREBASE_SERVICE_ACCOUNT_BASE64) — never committed to the repo.
 * In Kubernetes this is injected via a Secret.
 */
@Configuration
@Slf4j
public class FirebaseConfig {

    @Value("${firebase.service-account-base64}")
    private String serviceAccountBase64;

    @Bean
    public Firestore firestore() throws IOException {
        byte[] decoded = Base64.getDecoder().decode(serviceAccountBase64);
        GoogleCredentials credentials = GoogleCredentials.fromStream(
                new ByteArrayInputStream(decoded)
        );

        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(credentials)
                .build();

        if (FirebaseApp.getApps().isEmpty()) {
            FirebaseApp.initializeApp(options);
            log.info("Firebase initialized");
        }

        return FirestoreClient.getFirestore();
    }
}
