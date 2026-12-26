package paragcode;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class TieredRateLimiter {
	public enum Tier {
		PREMIUM,
		NORMAL,
		FREE
	}

	public static class TierConfig {
		public final double refillTokensPerSecond;
		public final double capacity;
		public final List<Tier> borrowOrder;
		public final double maxBorrowFraction;

		public TierConfig(
				double refillTokensPerSecond,
				double capacity,
				List<Tier> borrowOrder,
				double maxBorrowFraction
		) {
			this.refillTokensPerSecond = refillTokensPerSecond;
			this.capacity = capacity;
			this.borrowOrder = borrowOrder;
			this.maxBorrowFraction = maxBorrowFraction;
		}
	}

	public static class Decision {
		public final boolean allowed;
		public final String tenantId;
		public final Tier tier;
		public final String reason;

		public Decision(boolean allowed,
						String tenantId,
						Tier tier,
						String reason) {
			this.allowed = allowed;
			this.tenantId = tenantId;
			this.tier = tier;
			this.reason = reason;
		}

		@Override
		public String toString() {
			return String.format("[%s] tenant=%s tier=%-7s -> %s", allowed ? "ALLOWED " : "THROTTLED", tenantId, tier, reason);
		}
	}

	private static class Bucket {
		double tokens;
		final double capacity;
		final double refillPerSecond;
		long lastRefillNanos;

		public Bucket(TierConfig config, long nowNanos) {
			this.tokens = config.capacity;
			this.capacity = config.capacity;
			this.refillPerSecond = config.refillTokensPerSecond;
			this.lastRefillNanos = nowNanos;
		}

		void refill(long nowNanos) {
			if (nowNanos <= lastRefillNanos) return;
			double elapsedSeconds = (nowNanos - lastRefillNanos)/1_000_000_000.0;
			tokens = Math.min(capacity, tokens + Math.floor(elapsedSeconds * refillPerSecond));
			lastRefillNanos = nowNanos;
		}
	}

	private static class TenantLimiter {
		final String tenantId;
		final Map<Tier, Bucket> buckets = new EnumMap<>(Tier.class);
		final Map<Tier, TierConfig> configs;
		final ReentrantLock lock = new ReentrantLock();

		TenantLimiter(String tenantId, Map<Tier, TierConfig> configs) {
			this.tenantId = tenantId;
			this.configs = configs;
			long now = System.nanoTime();
			for (Tier tier: Tier.values()) {
			    this.buckets.put(tier, new Bucket(configs.get(tier), now));
			}
		}

		Decision tryAcquire(Tier tier, double permits) {
			lock.lock();
			try {
				long now = System.nanoTime();
				for (Bucket b: buckets.values()) {
					b.refill(now);
				}

				Bucket own = buckets.get(tier);

				// 1. Use own quota first
				if (own.tokens >= permits) {
					own.tokens -= permits;
					return new Decision(true, tenantId, tier,
							String.format("used own quota (remaining=%.1f)", own.tokens));
				}

				// 2. Borrow remainer from configured donors
				double remainingNeeded = permits - own.tokens;
				TierConfig cfg = configs.get(tier);

				double totalBorrowable = 0.0;
				Map<Tier, Double> plannedBorrow = new EnumMap<>(Tier.class);

				for (Tier donorTier: cfg.borrowOrder) {
					if (donorTier == tier) continue;
					Bucket donor = buckets.get(donorTier);
					double allowedFromDonor = donor.tokens * cfg.maxBorrowFraction;
					double take = Math.min(allowedFromDonor, remainingNeeded - totalBorrowable);
					if (take > 0) {
						plannedBorrow.put(donorTier, take);
						totalBorrowable += take;
					}
					if (totalBorrowable >= remainingNeeded - 1e-9) {
						break;
					}
				}

				if (totalBorrowable >= remainingNeeded - 1e-9) {
					double usedOwn = own.tokens;
					own.tokens = 0.0;
					StringBuilder detail = new StringBuilder();
					detail.append(String.format("used own=%.1f + borrowed ", usedOwn));
					for (Map.Entry<Tier, Double> entry: plannedBorrow.entrySet()) {
						Bucket donor = buckets.get(entry.getKey());
						donor.tokens -= entry.getValue();
						detail.append(String.format("%s=%.1f (left=%.1f) ", entry.getKey(), entry.getValue(), donor.tokens));
					}

					return new Decision(true, tenantId, tier, detail.toString().trim());
				}
				return new Decision(false, tenantId, tier,
						String.format("Insufficient quota (own=%.1f, borrowable=%.1f)", own.tokens, totalBorrowable));
			} finally {
				lock.unlock();
			}
		}
	}

	private final Map<Tier, TierConfig> defaultConfigs;
	private final ConcurrentHashMap<String, TenantLimiter> tenantLimiters = new ConcurrentHashMap<>();

	public TieredRateLimiter(Map<Tier, TierConfig> defaultConfigs) {
		this.defaultConfigs = defaultConfigs;
		for (Tier tier: Tier.values()) {
			TierConfig config = defaultConfigs.get(tier);
			if (config == null) {
				throw new IllegalArgumentException("Missing config for tier: " + tier);
			}

			this.defaultConfigs.put(tier, config);
		}
	}

	public Decision tryAcquire(String tenantId, Tier tier) {
		return tryAcquire(tenantId, tier, 1.0);
	}

	public Decision tryAcquire(String tenantId, Tier tier, double permits) {
		if (permits <= 0) {
			return new Decision(true, tenantId, tier, "no permits required");
		}

		TenantLimiter limiter = tenantLimiters.computeIfAbsent(
				tenantId,
				id -> new TenantLimiter(id, defaultConfigs)
		);

		return limiter.tryAcquire(tier, permits);
	}

	public static void main(String[] args) throws InterruptedException {
		Map<Tier, TierConfig> configs = new EnumMap<>(Tier.class);

		configs.put(Tier.PREMIUM,
				new TierConfig(4.0, 5.0, List.of(), 0.0));
		configs.put(Tier.NORMAL,
				new TierConfig(2.0, 3.0, List.of(Tier.PREMIUM), 0.5));
		configs.put(Tier.FREE,
				new TierConfig(1.0, 2.0, List.of(Tier.PREMIUM, Tier.NORMAL), 0.5));

		TieredRateLimiter limiter = new TieredRateLimiter(configs);

		System.out.println("===1. Traffic spikes on tenant-a: FREE bursts (6 requestS) === ");
		// FREE has 2 own tokens, then borrows up to 50% of PREMIUM's available tokens per request
		for (int i = 1; i <= 6; ++i) {
			System.out.println("Req# " + " " + limiter.tryAcquire("tenant-a", Tier.FREE));
		}

		System.out.println("\n=== 2. Traffic spike on tenant-a: NORMAL burst (4 requests) ===");
		for (int i = 1; i <= 4; i++) {
			System.out.println("Req #" + i + " " + limiter.tryAcquire("tenant-a", Tier.NORMAL));
		}

		System.out.println("\n=== 3. PREMIUM burst on tenant-a (still has reserved tokens) ===");
		for (int i = 1; i <= 3; i++) {
			System.out.println("Req #" + i + " " + limiter.tryAcquire("tenant-a", Tier.PREMIUM));
		}

		System.out.println("\n=== 4. Isolation check: tenant-b is unaffected by tenant-a's spike ===");
		System.out.println("Req #1 " + limiter.tryAcquire("tenant-b", Tier.FREE));
		System.out.println("Req #2 " + limiter.tryAcquire("tenant-b", Tier.NORMAL));
		System.out.println("Req #3 " + limiter.tryAcquire("tenant-b", Tier.PREMIUM));

		System.out.println("\n=== 5. Wait 1 second for refill, then retry tenant-a FREE ===");
		Thread.sleep(1000);
		System.out.println("Req #1 " + limiter.tryAcquire("tenant-a", Tier.FREE));
		System.out.println("Req #2 " + limiter.tryAcquire("tenant-a", Tier.FREE));
	}
}
