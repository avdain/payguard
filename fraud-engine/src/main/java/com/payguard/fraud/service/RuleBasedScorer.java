package com.payguard.fraud.service;

import com.payguard.fraud.dto.FraudScoreResult;
import com.payguard.fraud.dto.TransactionFeatures;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@Slf4j
public class RuleBasedScorer {

    @Value("${fraud.thresholds.approve-max}")
    private double approveMax;

    @Value("${fraud.thresholds.review-max}")
    private double reviewMax;

    @Value("${fraud.model.version}")
    private String modelVersion;

    /**
     * Applies deterministic fraud rules and returns the decision used by payment-service.
     */
    public FraudScoreResult score(String transactionId, TransactionFeatures features) {
        long startTime = System.currentTimeMillis();

        double score = 0.0;
        List<String> factors = new ArrayList<>();
        Map<String, Object> featureMap = buildFeatureMap(features);

        // Raises risk when the charge is far above the user's usual amount.
        if (features.getUserAvgAmountCents() > 0) {
            double deviation = (double) features.getAmountCents() / features.getUserAvgAmountCents();
            if (deviation > 5.0) {
                score += 0.25;
                factors.add("extreme_amount_deviation");
            } else if (deviation > 3.0) {
                score += 0.15;
                factors.add("high_amount_deviation");
            } else if (deviation < 1.5) {
                factors.add("normal_amount");
            }
        }

        // Raises risk when many transactions occur in the one-hour window.
        if (features.getTxVelocity1h() > 10) {
            score += 0.20;
            factors.add("extreme_velocity_1h");
        } else if (features.getTxVelocity1h() > 5) {
            score += 0.10;
            factors.add("high_velocity_1h");
        }

        // Raises risk for unusually high transaction volume across 24 hours.
        if (features.getTxVelocity24h() > 50) {
            score += 0.10;
            factors.add("extreme_velocity_24h");
        }

        // Raises risk when card and merchant countries differ.
        if (features.isCountryMismatch()) {
            score += 0.20;
            factors.add("country_mismatch");
        } else {
            factors.add("matching_country");
        }

        // Raises risk for first-time buyer and merchant relationships.
        if (features.isNewMerchant()) {
            score += 0.05;
            factors.add("new_merchant");
        } else {
            factors.add("known_merchant");
        }

        // Raises risk when recent failed payment attempts are present.
        if (features.getFailedAttempts24h() > 5) {
            score += 0.15;
            factors.add("many_failed_attempts");
        } else if (features.getFailedAttempts24h() > 2) {
            score += 0.08;
            factors.add("some_failed_attempts");
        }

        // Raises risk for transactions during low-activity overnight hours.
        if (features.getHourOfDay() >= 1 && features.getHourOfDay() <= 5) {
            score += 0.05;
            factors.add("unusual_hour");
        }

        // Keeps the normalized score within the API contract.
        score = Math.min(score, 1.0);

        // Maps the normalized score to the configured payment decision.
        String decision;
        if (score < approveMax) {
            decision = "APPROVE";
        } else if (score < reviewMax) {
            decision = "REVIEW";
        } else {
            decision = "BLOCK";
        }

        int latencyMs = (int) (System.currentTimeMillis() - startTime);

        if (factors.isEmpty()) {
            factors.add("low_risk_profile");
        }

        return FraudScoreResult.builder()
                .transactionId(transactionId)
                .fraudScore(score)
                .decision(decision)
                .contributingFactors(factors)
                .modelVersion(modelVersion)
                .latencyMs(latencyMs)
                .fallbackUsed(false)
                .features(featureMap)
                .build();
    }

    private Map<String, Object> buildFeatureMap(TransactionFeatures f) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("amount_cents", f.getAmountCents());
        map.put("hour_of_day", f.getHourOfDay());
        map.put("day_of_week", f.getDayOfWeek());
        map.put("merchant_category", f.getMerchantCategory());
        map.put("user_avg_amount_cents", f.getUserAvgAmountCents());
        map.put("amount_deviation", f.getAmountDeviation());
        map.put("tx_velocity_1h", f.getTxVelocity1h());
        map.put("tx_velocity_24h", f.getTxVelocity24h());
        map.put("is_new_merchant", f.isNewMerchant());
        map.put("country_mismatch", f.isCountryMismatch());
        map.put("failed_attempts_24h", f.getFailedAttempts24h());
        return map;
    }
}
