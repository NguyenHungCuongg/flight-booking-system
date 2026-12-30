package vn.edu.uit.flightbooking.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.TestUsers;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.Role;

/**
 * Kiểm chứng chống TOCTOU khi 2 Quản trị viên đồng thời khoá nhau: luôn còn ít nhất 1 ADMIN hoạt động.
 * Không dùng {@code @Transactional} vì các thread cần thấy dữ liệu đã commit và chạy transaction độc lập.
 */
@IntegrationTest
class LastActiveAdminConcurrencyTest {

	@Autowired
	AccountService accounts;

	@Autowired
	JdbcClient jdbc;

	@Test
	void concurrentLockOfTwoActiveAdminsKeepsAtLeastOneActive() throws Exception {
		List<Long> previousActiveAdmins = jdbc.sql("""
				SELECT u.id FROM users u JOIN roles r ON r.id = u.role_id
				WHERE r.is_admin = true AND u.status = 'ACTIVE'
				""").query(Long.class).list();

		long adminA = TestUsers.create(jdbc, Role.ADMIN, TestUsers.randomEmail());
		long adminB = TestUsers.create(jdbc, Role.ADMIN, TestUsers.randomEmail());

		try {
			// Tạm khoá mọi ADMIN khác để trong DB chỉ có đúng 2 ADMIN hoạt động là adminA và adminB
			if (!previousActiveAdmins.isEmpty()) {
				jdbc.sql("UPDATE users SET status = 'LOCKED' WHERE id IN (:ids)")
					.param("ids", previousActiveAdmins)
					.update();
			}

			CountDownLatch ready = new CountDownLatch(2);
			CountDownLatch start = new CountDownLatch(1);
			ExecutorService pool = Executors.newFixedThreadPool(2);
			try {
				Future<String> f1 = pool.submit(() -> lockPeer(ready, start, adminA, adminB));
				Future<String> f2 = pool.submit(() -> lockPeer(ready, start, adminB, adminA));

				assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
				start.countDown();

				List<String> outcomes = List.of(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));
				assertThat(outcomes).containsExactlyInAnyOrder("OK", "INVALID_STATE");

				long activeAdminsLeft = jdbc.sql("""
						SELECT COUNT(*) FROM users u JOIN roles r ON r.id = u.role_id
						WHERE r.is_admin = true AND u.status = 'ACTIVE'
						""").query(Long.class).single();
				assertThat(activeAdminsLeft).isEqualTo(1L);
			}
			finally {
				pool.shutdownNow();
			}
		}
		finally {
			if (!previousActiveAdmins.isEmpty()) {
				jdbc.sql("UPDATE users SET status = 'ACTIVE' WHERE id IN (:ids)")
					.param("ids", previousActiveAdmins)
					.update();
			}
			jdbc.sql("DELETE FROM users WHERE id IN (?, ?)").params(adminA, adminB).update();
		}
	}

	private String lockPeer(CountDownLatch ready, CountDownLatch start, long actorId, long targetId) throws Exception {
		ready.countDown();
		start.await(5, TimeUnit.SECONDS);
		try {
			accounts.setStatus(actorId, targetId, UserStatus.LOCKED);
			return "OK";
		}
		catch (BusinessException e) {
			if (e.code() == ErrorCode.INVALID_STATE) {
				return "INVALID_STATE";
			}
			throw e;
		}
	}

}
