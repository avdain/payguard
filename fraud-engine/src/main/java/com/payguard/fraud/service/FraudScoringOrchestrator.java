package com.payguard.fraud.service;

import com.payguard.fraud.config.KafkaConfig;
import com.payguard.fraud.dto.FraudScoreResult;
import com.payguard.fraud.dto.TransactionFeatures;
import com.payguard.fraud.entity.FraudAuditLog;
import com.payguard.fraud.repository.FraudAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class FraudScoringOrchestrator {

    private final RuleBasedScorer ruleBasedScorer;
    private final VelocityTracker velocityTracker;
    private final ScoreCache scoreCache;
    private final FraudAuditLogRepository auditLogRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Coordinates cached scoring, Redis feature lookup, auditing, and fraud events.
     */
    public FraudScoreResult scoreTransaction(String transactionId, String merchantId,
                                              long amountCents, String currency,
                                              String customerEmail, String merchantCategory,
                                              String country, long timestamp) {
        long startTime = System.currentTimeMillis();

        // Reuses a recent score for identical merchant, amount, and customer input.
        Optional<FraudScoreResult> cached = scoreCache.get(merchantId, amountCents, customerEmail);
        if (cached.isPresent()) {
            log.info("Cache hit for transaction {}", transactionId);
            FraudScoreResult cachedResult = cached.get();
            cachedResult.setTransactionId(transactionId);
            return cachedResult;
        }

        // Reads Redis counters used by the rule-based scorer.
        int velocity1h = velocityTracker.getCount(customerEmail, "1h");
        int velocity24h = velocityTracker.getCount(customerEmail, "24h");
        int failedAttempts = velocityTracker.getFailedAttempts(customerEmail);

        // Derives time fields used by unusual-hour scoring.
        Instant instant = Instant.ofEpochSecond(timestamp);
        ZonedDateTime zdt = instant.atZone(ZoneId.of("UTC"));
        int hourOfDay = zdt.getHour();
        int dayOfWeek = zdt.getDayOfWeek().getValue();

        // Uses a starter average until historical merchant/customer data is available.
        long avgAmount = 5000L; // TODO: Replace default with history or profile data.
        double deviation = avgAmount > 0 ? (double) amountCents / avgAmount : 1.0;

        // Builds the scorer input from request data and derived features.
        TransactionFeatures features = TransactionFeatures.builder()
                .amountCents(amountCents)
                .hourOfDay(hourOfDay)
                .dayOfWeek(dayOfWeek)
                .merchantCategory(merchantCategory != null ? merchantCategory : "unknown")
                .userAvgAmountCents(avgAmount)
                .amountDeviation(deviation)
                .txVelocity1h(velocity1h)
                .txVelocity24h(velocity24h)
                .newMerchant(false) // TODO: Populate from transaction history.
                .countryMismatch(false) // TODO: Compare card country with merchant country.
                .failedAttempts24h(failedAttempts)
                .build();

        // Produces the fraud decision returned to payment-service.
        FraudScoreResult result = ruleBasedScorer.score(transactionId, features);

        // Reports full orchestration latency instead of scorer-only latency.
        int totalLatency = (int) (System.currentTimeMillis() - startTime);
        result.setLatencyMs(totalLatency);

        // Stores the result for short-lived duplicate scoring requests.
        scoreCache.put(merchantId, amountCents, customerEmail, result);

        // Records this transaction for future velocity-based scores.
        velocityTracker.incrementAndGet(customerEmail, "1h", Duration.ofHours(1));
        velocityTracker.incrementAndGet(customerEmail, "24h", Duration.ofHours(24));

        // Persists scoring evidence for audit and debugging.
        saveAuditLog(transactionId, merchantId, result);

        // Publishes fraud events consumed by notification and analytics flows.
        publishEvents(transactionId, merchantId, amountCents, result);

        log.info("Scored transaction {} → {} (score={}, latency={}ms)",
                transactionId, result.getDecision(), result.getFraudScore(), totalLatency);

        return result;
    }

    private void saveAuditLog(String transactionId, String merchantId, FraudScoreResult result) {
        try {
            FraudAuditLog auditLog = FraudAuditLog.builder()
                    .transactionId(UUID.fromString(transactionId))
                    .merchantId(UUID.fromString(merchantId))
                    .fraudScore(BigDecimal.valueOf(result.getFraudScore()))
                    .decision(result.getDecision())
                    .modelVersion(result.getModelVersion())
                    .featuresJson(result.getFeatures())
                    .contributingFactors(result.getContributingFactors())
                    .latencyMs(result.getLatencyMs())
                    .fallbackUsed(result.isFallbackUsed())
                    .build();

            auditLogRepository.save(auditLog);
        } catch (Exception e) {
            // Keeps payment authorization responsive even if audit persistence fails.
            log.error("Failed to save audit log for transaction {}: {}", transactionId, e.getMessage());
        }
    }

    private void publishEvents(String transactionId, String merchantId,
                                long amountCents, FraudScoreResult result) {
        try {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("eventId", "evt_" + UUID.randomUUID().toString().substring(0, 8));
            event.put("eventType", "fraud.scored");
            event.put("timestamp", Instant.now().toString());
            event.put("source", "fraud-engine");
            event.put("data", Map.of(
                    "transactionId", transactionId,
                    "merchantId", merchantId,
                    "fraudScore", result.getFraudScore(),
                    "decision", result.getDecision(),
                    "modelVersion", result.getModelVersion(),
                    "latencyMs", result.getLatencyMs(),
                    "fallbackUsed", result.isFallbackUsed()
            ));

            kafkaTemplate.send(KafkaConfig.FRAUD_SCORED_TOPIC, transactionId, event);

            // Emits a separate alert event for blocked high-risk transactions.
            if ("BLOCK".equals(result.getDecision())) {
                Map<String, Object> alertEvent = new LinkedHashMap<>();
                alertEvent.put("eventId", "evt_" + UUID.randomUUID().toString().substring(0, 8));
                alertEvent.put("eventType", "fraud.alert.high");
                alertEvent.put("timestamp", Instant.now().toString());
                alertEvent.put("source", "fraud-engine");
                alertEvent.put("data", Map.of(
                        "transactionId", transactionId,
                        "merchantId", merchantId,
                        "fraudScore", result.getFraudScore(),
                        "decision", result.getDecision(),
                        "amountCents", amountCents,
                        "contributingFactors", result.getContributingFactors()
                ));

                kafkaTemplate.send(KafkaConfig.FRAUD_ALERT_HIGH_TOPIC, merchantId, alertEvent);
                log.warn("HIGH FRAUD ALERT: transaction={}, score={}", transactionId, result.getFraudScore());
            }
        } catch (Exception e) {
            // Keeps the scoring response available even if event publication fails.
            log.error("Failed to publish fraud event for transaction {}: {}", transactionId, e.getMessage());
        }
    }
}
