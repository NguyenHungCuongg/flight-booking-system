package vn.edu.uit.flightbooking.identity.infra;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import vn.edu.uit.flightbooking.identity.domain.User;
import vn.edu.uit.flightbooking.identity.domain.UserAccessState;
import vn.edu.uit.flightbooking.identity.domain.UserStatus;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);

	long countByRoleId(long roleId);

	@Query("""
			SELECT COUNT(u) FROM User u
			WHERE u.role.admin = true AND u.status = vn.edu.uit.flightbooking.identity.domain.UserStatus.ACTIVE
			""")
	long countActiveAdmins();

	@Query("""
			SELECT new vn.edu.uit.flightbooking.identity.domain.UserAccessState(
				u.status, r.id, r.code, r.admin, r.customer
			)
			FROM User u JOIN u.role r WHERE u.id = :id
			""")
	Optional<UserAccessState> findAccessStateById(long id);

	/** FR-110: {@code pattern} dạng {@code %chuỗi thường%}, khớp email hoặc họ tên; lọc thêm theo nhóm và trạng thái. */
	@Query("""
			SELECT u FROM User u
			WHERE (:roleId IS NULL OR u.role.id = :roleId)
			  AND (:status IS NULL OR u.status = :status)
			  AND (lower(u.email) LIKE :pattern ESCAPE '\\' OR lower(u.fullName) LIKE :pattern ESCAPE '\\')
			ORDER BY u.id DESC
			""")
	Page<User> search(String pattern, Long roleId, UserStatus status, Pageable pageable);

}
