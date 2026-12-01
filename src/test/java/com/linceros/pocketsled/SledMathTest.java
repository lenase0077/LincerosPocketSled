package com.linceros.pocketsled;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SledMathTest {
    public static void main(String[] args) {
        // 1. Forward XZ math (yaw=0 -> -Z, PI/2 -> -X, PI -> +Z)
        double[] f0 = SledMath.forwardXZ(0f);
        near(f0[0], 0.0, "yaw 0 x");
        near(f0[1], -1.0, "yaw 0 z");
        double[] f90 = SledMath.forwardXZ((float) (Math.PI / 2.0));
        near(f90[0], -1.0, "yaw 90 x");
        near(f90[1], 0.0, "yaw 90 z");
        double[] f180 = SledMath.forwardXZ((float) Math.PI);
        near(f180[0], 0.0, "yaw 180 x");
        near(f180[1], 1.0, "yaw 180 z");

        // 2. Tow velocity math: leader at (0, 64, -10) facing north (yaw=0), target 2.2 blocks behind -> (0, 64, -7.8)
        double[] pull = SledMath.computeTowVelocity(0, 64, -10, 0f, 0, 64, -2, 2.2, 14.0);
        check(pull != null && pull[2] < 0.0 && Math.abs(pull[0]) < 0.01, "Follower pulls north (-Z) toward leader");

        // Deadzone check: follower already at target (0, 64, -7.7)
        double[] stop = SledMath.computeTowVelocity(0, 64, -10, 0f, 0, 64, -7.7, 2.2, 14.0);
        check(stop != null && stop[0] == 0.0 && stop[1] == 0.0 && stop[2] == 0.0, "Follower in deadzone stops pulling");

        // Slope hop check: leader 1.2 blocks higher
        double[] hop = SledMath.computeTowVelocity(0, 65.2, -10, 0f, 0, 64.0, -5.0, 2.2, 14.0);
        check(hop != null && hop[1] > 1.0, "Follower receives gentle upward hop on slope/stairs");

        // Auto-break when distance > 24 blocks
        double[] snapped = SledMath.computeTowVelocity(0, 64, -30, 0f, 0, 64, 0, 2.0, 26.0);
        check(snapped == null, "Tow link snaps cleanly above 24 blocks");

        // Feedforward velocity matching: follower at target distance behind fast-moving leader matches speed
        double[] matched = SledMath.computeTowVelocity(0, 64, -10, 0f, 0.0, 0.0, -18.0, 0, 64, -8.0, 2.0, 26.0);
        check(matched != null && matched[2] <= -17.5, "Follower matches leader speed via feedforward");

        // 3. Slipstream trail bounds
        check(SledMath.isWithinTrailPoint(1.5, 64.5, 1.5, 0.0, 64.0, 0.0, 3.0), "Inside 3-block slipstream radius");
        check(!SledMath.isWithinTrailPoint(4.0, 64.0, 0.0, 0.0, 64.0, 0.0, 3.0), "Outside slipstream radius");
        check(!SledMath.isWithinTrailPoint(0.0, 70.0, 0.0, 0.0, 64.0, 0.0, 3.0), "Too far vertically");

        // 4. Train cycle & length cap checks
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        Map<UUID, UUID> map = new HashMap<>();
        check(SledMath.wouldCreateCycle(a, a, map, 12), "Self hitch rejected");
        map.put(b, a); // B -> A
        check(SledMath.wouldCreateCycle(a, b, map, 12), "2-node cycle A->B->A rejected");
        map.put(c, b); // C -> B -> A
        check(SledMath.wouldCreateCycle(a, c, map, 12), "3-node cycle A->C->B->A rejected");
        UUID d = UUID.randomUUID();
        check(!SledMath.wouldCreateCycle(d, c, map, 12), "Valid 4-sled train allowed");
        check(SledMath.wouldCreateCycle(d, c, map, 3), "Train exceeding maxTrainLength rejected");

        // 5. Cone aiming check
        check(SledMath.isFacingTarget(0, 4, 0f, 0, 0), "Facing north (-Z) toward friend");
        check(!SledMath.isFacingTarget(0, 4, (float) Math.PI, 0, 0), "Facing away (+Z) from friend");

        // 6. Spatial 3D bell throttle check
        check(SledMath.isWithinBellThrottle(2_000L, 1_000L, 1_500L, 10, 64, 10, 14, 64, 10, 12.0),
                "Nearby bell within 1.5s is throttled");
        check(!SledMath.isWithinBellThrottle(3_000L, 1_000L, 1_500L, 10, 64, 10, 14, 64, 10, 12.0),
                "Expired bell window allows new 3D bell");
        check(!SledMath.isWithinBellThrottle(2_000L, 1_000L, 1_500L, 10, 64, 10, 35, 64, 10, 12.0),
                "Distant bell >12 blocks is not throttled");

        System.out.println("SledMath tests passed");
    }

    private static void near(double actual, double expected, String msg) {
        if (Math.abs(actual - expected) > 1e-6) {
            throw new AssertionError(msg + ": expected " + expected + " got " + actual);
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Failed: " + msg);
    }
}
