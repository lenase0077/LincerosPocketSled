package com.linceros.pocketsled;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure physics, trail-matching, cone-targeting, and train-cycle math for LincerosPocketSled
 * (unit-testable without Hytale server runtime dependencies).
 */
public final class SledMath {
    public static final double MAX_HITCH_BREAK_DIST = 24.0;
    public static final double TOW_DEADZONE_DIST = 0.45;

    private SledMath() { }

    /**
     * Hytale horizontal forward unit vector on XZ plane for yaw in radians: (-sin(yaw), -cos(yaw)).
     */
    public static double[] forwardXZ(float yawRad) {
        return new double[] { -Math.sin(yawRad), -Math.cos(yawRad) };
    }

    /**
     * Convenience overload without leader velocity feedforward (treats leader velocity as zero).
     */
    public static double[] computeTowVelocity(double leaderX, double leaderY, double leaderZ, float leaderYaw,
            double followerX, double followerY, double followerZ,
            double targetFollowDist, double maxPullSpeed) {
        return computeTowVelocity(leaderX, leaderY, leaderZ, leaderYaw,
                0.0, 0.0, 0.0,
                followerX, followerY, followerZ,
                targetFollowDist, maxPullSpeed);
    }

    /**
     * Computes a velocity-matched feedforward + spring tow velocity pulling a hitched follower toward
     * a point {@code targetFollowDist} blocks behind {@code leader} along {@code leaderYaw}.
     * Returns {@code null} if the gap exceeds {@value #MAX_HITCH_BREAK_DIST} blocks (auto-break),
     * or {0, 0, 0} when already inside the comfortable follow deadzone and the leader is stationary.
     */
    public static double[] computeTowVelocity(double leaderX, double leaderY, double leaderZ, float leaderYaw,
            double leaderVx, double leaderVy, double leaderVz,
            double followerX, double followerY, double followerZ,
            double targetFollowDist, double maxPullSpeed) {
        double gapDx = leaderX - followerX;
        double gapDy = leaderY - followerY;
        double gapDz = leaderZ - followerZ;
        if (gapDx * gapDx + gapDy * gapDy + gapDz * gapDz > MAX_HITCH_BREAK_DIST * MAX_HITCH_BREAK_DIST) {
            return null;
        }

        double[] fwd = forwardXZ(leaderYaw);
        double targetX = leaderX - fwd[0] * targetFollowDist;
        double targetZ = leaderZ - fwd[1] * targetFollowDist;

        double dx = targetX - followerX;
        double dz = targetZ - followerZ;
        double horizDist = Math.sqrt(dx * dx + dz * dz);
        double leaderHorizSpeed = Math.hypot(leaderVx, leaderVz);
        if (horizDist <= TOW_DEADZONE_DIST && leaderHorizSpeed < 0.5) {
            return new double[] { 0.0, 0.0, 0.0 };
        }

        double vx = leaderVx + dx * 3.8;
        double vz = leaderVz + dz * 3.8;
        double totalSpeed = Math.hypot(vx, vz);
        if (totalSpeed > maxPullSpeed && totalSpeed > 1e-6) {
            double clamp = maxPullSpeed / totalSpeed;
            vx *= clamp;
            vz *= clamp;
        }

        double dy = leaderY - followerY;
        double vy = (dy >= 0.45 && dy <= 4.0)
                ? Math.max(4.2, Math.min(9.5, dy * 3.5 + Math.max(0.0, leaderVy)))
                : 0.0;
        return new double[] { vx, vy, vz };
    }

    public static boolean isWithinTrailPoint(double px, double py, double pz,
            double tx, double ty, double tz, double radius) {
        double dx = px - tx;
        double dz = pz - tz;
        double dy = Math.abs(py - ty);
        return (dx * dx + dz * dz) <= (radius * radius) && dy <= 2.5;
    }

    /**
     * Walks the leader chain starting from {@code candidateLeader} to ensure attaching
     * {@code follower} neither creates a cycle (A->B->A) nor exceeds {@code maxTrainLength}.
     */
    public static boolean wouldCreateCycle(UUID follower, UUID candidateLeader,
            Map<UUID, UUID> hitchMap, int maxTrainLength) {
        if (follower == null || candidateLeader == null) return true;
        if (follower.equals(candidateLeader)) return true;
        if (hitchMap == null) return false;

        Set<UUID> visited = new HashSet<>();
        visited.add(follower);
        UUID cur = candidateLeader;
        int steps = 1;
        while (cur != null) {
            if (!visited.add(cur)) {
                return true;
            }
            steps++;
            if (steps > maxTrainLength) {
                return true;
            }
            cur = hitchMap.get(cur);
        }
        return false;
    }

    /**
     * Checks whether {@code target} lies inside a ~60-degree forward look cone (dot >= 0.5)
     * or within immediate touching range (< 0.8 blocks).
     */
    public static boolean isFacingTarget(double px, double pz, float yawRad, double tx, double tz) {
        double dx = tx - px;
        double dz = tz - pz;
        double distSq = dx * dx + dz * dz;
        if (distSq < 0.64) return true;
        double invDist = 1.0 / Math.sqrt(distSq);
        double[] fwd = forwardXZ(yawRad);
        double dot = (dx * invDist) * fwd[0] + (dz * invDist) * fwd[1];
        return dot >= 0.5;
    }

    /**
     * Spatial multiplayer rate-limit helper for 3D bell sounds: returns true when an existing
     * bell sound within {@code radius} blocks is still inside {@code windowMs} (so a new 3D sound should be skipped).
     */
    public static boolean isWithinBellThrottle(long nowMs, long lastBellMs, long windowMs,
            double x1, double y1, double z1, double x2, double y2, double z2, double radius) {
        if (lastBellMs <= 0L || (nowMs - lastBellMs) >= windowMs) {
            return false;
        }
        double dx = x1 - x2;
        double dy = y1 - y2;
        double dz = z1 - z2;
        return (dx * dx + dy * dy + dz * dz) <= (radius * radius);
    }
}
