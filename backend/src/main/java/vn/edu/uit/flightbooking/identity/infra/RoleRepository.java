package vn.edu.uit.flightbooking.identity.infra;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import vn.edu.uit.flightbooking.identity.domain.RoleEntity;

public interface RoleRepository extends JpaRepository<RoleEntity, Long> {

	Optional<RoleEntity> findByCode(String code);

	boolean existsByCode(String code);

	boolean existsByNameIgnoreCase(String name);

	boolean existsByNameIgnoreCaseAndIdNot(String name, long id);

	@Query("SELECT r FROM RoleEntity r WHERE r.customer = false ORDER BY r.admin DESC, r.system DESC, r.id ASC")
	List<RoleEntity> findInternalRoles();

	/** Khoá hàng nhóm Quản trị viên để tuần tự hoá kiểm tra bảo vệ ADMIN hoạt động cuối cùng. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT r FROM RoleEntity r WHERE r.admin = true")
	List<RoleEntity> lockAdminRoles();

}
