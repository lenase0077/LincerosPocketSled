package com.linceros.pocketsled;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

/**
 * Configuration for LincerosPocketSled with validated bounds for speed, drift, slipstream, and train hitching.
 */
public final class PocketSledConfig {
    public static final double MIN_SPEED_MUL = 1.0;
    public static final double MAX_SPEED_MUL = 3.0;
    public static final double MIN_SPRINT_MUL = 1.0;
    public static final double MAX_SPRINT_MUL = 2.5;
    public static final double MIN_DRIFT_ACCEL = 0.2;
    public static final double MAX_DRIFT_ACCEL = 1.0;
    public static final double MIN_SLIPSTREAM_BONUS = 0.0;
    public static final double MAX_SLIPSTREAM_BONUS = 1.0;
    public static final int MIN_SLIPSTREAM_MS = 500;
    public static final int MAX_SLIPSTREAM_MS = 10_000;
    public static final double MIN_SLIPSTREAM_RADIUS = 1.0;
    public static final double MAX_SLIPSTREAM_RADIUS = 6.0;
    public static final int MIN_BOOST_CD_MS = 500;
    public static final int MAX_BOOST_CD_MS = 30_000;
    public static final double MIN_BOOST_STRENGTH = 3.0;
    public static final double MAX_BOOST_STRENGTH = 25.0;
    public static final int MIN_TRAIN_LEN = 2;
    public static final int MAX_TRAIN_LEN = 32;

    public static final BuilderCodec<PocketSledConfig> CODEC = BuilderCodec
            .builder(PocketSledConfig.class, PocketSledConfig::new)
            .append(new KeyedCodec<>("Enabled", Codec.BOOLEAN),
                    (c, v, e) -> c.enabled = v, (c, e) -> c.enabled).add()
            .append(new KeyedCodec<>("SledSpeedMultiplier", Codec.DOUBLE),
                    (c, v, e) -> c.sledSpeedMultiplier = v, (c, e) -> c.sledSpeedMultiplier).add()
            .append(new KeyedCodec<>("SledSprintMultiplier", Codec.DOUBLE),
                    (c, v, e) -> c.sledSprintMultiplier = v, (c, e) -> c.sledSprintMultiplier).add()
            .append(new KeyedCodec<>("SledDriftAcceleration", Codec.DOUBLE),
                    (c, v, e) -> c.sledDriftAcceleration = v, (c, e) -> c.sledDriftAcceleration).add()
            .append(new KeyedCodec<>("SlipstreamBonusMultiplier", Codec.DOUBLE),
                    (c, v, e) -> c.slipstreamBonusMultiplier = v, (c, e) -> c.slipstreamBonusMultiplier).add()
            .append(new KeyedCodec<>("SlipstreamDurationMs", Codec.INTEGER),
                    (c, v, e) -> c.slipstreamDurationMs = v, (c, e) -> c.slipstreamDurationMs).add()
            .append(new KeyedCodec<>("SlipstreamRadius", Codec.DOUBLE),
                    (c, v, e) -> c.slipstreamRadius = v, (c, e) -> c.slipstreamRadius).add()
            .append(new KeyedCodec<>("BoostCooldownMs", Codec.INTEGER),
                    (c, v, e) -> c.boostCooldownMs = v, (c, e) -> c.boostCooldownMs).add()
            .append(new KeyedCodec<>("BoostStrength", Codec.DOUBLE),
                    (c, v, e) -> c.boostStrength = v, (c, e) -> c.boostStrength).add()
            .append(new KeyedCodec<>("AllowTrainHitch", Codec.BOOLEAN),
                    (c, v, e) -> c.allowTrainHitch = v, (c, e) -> c.allowTrainHitch).add()
            .append(new KeyedCodec<>("MaxTrainLength", Codec.INTEGER),
                    (c, v, e) -> c.maxTrainLength = v, (c, e) -> c.maxTrainLength).add()
            .build();

    private boolean enabled = true;
    private double sledSpeedMultiplier = 1.65;
    private double sledSprintMultiplier = 1.45;
    private double sledDriftAcceleration = 0.55;
    private double slipstreamBonusMultiplier = 0.30;
    private int slipstreamDurationMs = 2_500;
    private double slipstreamRadius = 3.0;
    private int boostCooldownMs = 3_000;
    private double boostStrength = 11.5;
    private boolean allowTrainHitch = true;
    private int maxTrainLength = 12;

    public boolean isEnabled() { return enabled; }
    public double getSledSpeedMultiplier() { return sledSpeedMultiplier; }
    public double getSledSprintMultiplier() { return sledSprintMultiplier; }
    public double getSledDriftAcceleration() { return sledDriftAcceleration; }
    public double getSlipstreamBonusMultiplier() { return slipstreamBonusMultiplier; }
    public int getSlipstreamDurationMs() { return slipstreamDurationMs; }
    public double getSlipstreamRadius() { return slipstreamRadius; }
    public int getBoostCooldownMs() { return boostCooldownMs; }
    public double getBoostStrength() { return boostStrength; }
    public boolean isAllowTrainHitch() { return allowTrainHitch; }
    public int getMaxTrainLength() { return maxTrainLength; }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setSledSpeedMultiplier(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Invalid speed multiplier");
        this.sledSpeedMultiplier = clamp(v, MIN_SPEED_MUL, MAX_SPEED_MUL);
    }
    public void setSledSprintMultiplier(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Invalid sprint multiplier");
        this.sledSprintMultiplier = clamp(v, MIN_SPRINT_MUL, MAX_SPRINT_MUL);
    }
    public void setSledDriftAcceleration(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Invalid drift acceleration");
        this.sledDriftAcceleration = clamp(v, MIN_DRIFT_ACCEL, MAX_DRIFT_ACCEL);
    }
    public void setSlipstreamBonusMultiplier(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Invalid slipstream multiplier");
        this.slipstreamBonusMultiplier = clamp(v, MIN_SLIPSTREAM_BONUS, MAX_SLIPSTREAM_BONUS);
    }
    public void setSlipstreamDurationMs(int ms) {
        this.slipstreamDurationMs = Math.max(MIN_SLIPSTREAM_MS, Math.min(MAX_SLIPSTREAM_MS, ms));
    }
    public void setSlipstreamRadius(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Invalid radius");
        this.slipstreamRadius = clamp(v, MIN_SLIPSTREAM_RADIUS, MAX_SLIPSTREAM_RADIUS);
    }
    public void setBoostCooldownMs(int ms) {
        this.boostCooldownMs = Math.max(MIN_BOOST_CD_MS, Math.min(MAX_BOOST_CD_MS, ms));
    }
    public void setBoostStrength(double v) {
        if (!Double.isFinite(v)) throw new IllegalArgumentException("Invalid boost strength");
        this.boostStrength = clamp(v, MIN_BOOST_STRENGTH, MAX_BOOST_STRENGTH);
    }
    public void setAllowTrainHitch(boolean allow) { this.allowTrainHitch = allow; }
    public void setMaxTrainLength(int len) {
        this.maxTrainLength = Math.max(MIN_TRAIN_LEN, Math.min(MAX_TRAIN_LEN, len));
    }

    public boolean validateAndFix() {
        boolean valid = true;
        if (!Double.isFinite(sledSpeedMultiplier) || sledSpeedMultiplier < MIN_SPEED_MUL || sledSpeedMultiplier > MAX_SPEED_MUL) {
            sledSpeedMultiplier = clamp(Double.isFinite(sledSpeedMultiplier) ? sledSpeedMultiplier : 1.65, MIN_SPEED_MUL, MAX_SPEED_MUL);
            valid = false;
        }
        if (!Double.isFinite(sledSprintMultiplier) || sledSprintMultiplier < MIN_SPRINT_MUL || sledSprintMultiplier > MAX_SPRINT_MUL) {
            sledSprintMultiplier = clamp(Double.isFinite(sledSprintMultiplier) ? sledSprintMultiplier : 1.45, MIN_SPRINT_MUL, MAX_SPRINT_MUL);
            valid = false;
        }
        if (!Double.isFinite(sledDriftAcceleration) || sledDriftAcceleration < MIN_DRIFT_ACCEL || sledDriftAcceleration > MAX_DRIFT_ACCEL) {
            sledDriftAcceleration = clamp(Double.isFinite(sledDriftAcceleration) ? sledDriftAcceleration : 0.55, MIN_DRIFT_ACCEL, MAX_DRIFT_ACCEL);
            valid = false;
        }
        if (!Double.isFinite(slipstreamBonusMultiplier) || slipstreamBonusMultiplier < MIN_SLIPSTREAM_BONUS || slipstreamBonusMultiplier > MAX_SLIPSTREAM_BONUS) {
            slipstreamBonusMultiplier = clamp(Double.isFinite(slipstreamBonusMultiplier) ? slipstreamBonusMultiplier : 0.30, MIN_SLIPSTREAM_BONUS, MAX_SLIPSTREAM_BONUS);
            valid = false;
        }
        if (slipstreamDurationMs < MIN_SLIPSTREAM_MS || slipstreamDurationMs > MAX_SLIPSTREAM_MS) {
            slipstreamDurationMs = Math.max(MIN_SLIPSTREAM_MS, Math.min(MAX_SLIPSTREAM_MS, slipstreamDurationMs));
            valid = false;
        }
        if (!Double.isFinite(slipstreamRadius) || slipstreamRadius < MIN_SLIPSTREAM_RADIUS || slipstreamRadius > MAX_SLIPSTREAM_RADIUS) {
            slipstreamRadius = clamp(Double.isFinite(slipstreamRadius) ? slipstreamRadius : 3.0, MIN_SLIPSTREAM_RADIUS, MAX_SLIPSTREAM_RADIUS);
            valid = false;
        }
        if (boostCooldownMs < MIN_BOOST_CD_MS || boostCooldownMs > MAX_BOOST_CD_MS) {
            boostCooldownMs = Math.max(MIN_BOOST_CD_MS, Math.min(MAX_BOOST_CD_MS, boostCooldownMs));
            valid = false;
        }
        if (!Double.isFinite(boostStrength) || boostStrength < MIN_BOOST_STRENGTH || boostStrength > MAX_BOOST_STRENGTH) {
            boostStrength = clamp(Double.isFinite(boostStrength) ? boostStrength : 11.5, MIN_BOOST_STRENGTH, MAX_BOOST_STRENGTH);
            valid = false;
        }
        if (maxTrainLength < MIN_TRAIN_LEN || maxTrainLength > MAX_TRAIN_LEN) {
            maxTrainLength = Math.max(MIN_TRAIN_LEN, Math.min(MAX_TRAIN_LEN, maxTrainLength));
            valid = false;
        }
        return valid;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
