package vn.edu.uit.flightbooking.identity.infra;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import vn.edu.uit.flightbooking.identity.domain.RoleEntity;

public interface RoleRepository extends JpaRepository<RoleEntity, Long> {

	Optional<RoleEntity> findByCode(String code);

	boolean existsByCode(String code);

	boolean existsByNameIgnoreCase(String name);

	boolean existsByNameIgnoreCaseAndIdNot(String name, long id);

	@Query("SELECT r FROM RoleEntity r WHERE r.customer = false ORDER BY r.admin DESC, r.system DESC, r.id ASC")
	List<RoleEntity> findInternalRoles();

}
