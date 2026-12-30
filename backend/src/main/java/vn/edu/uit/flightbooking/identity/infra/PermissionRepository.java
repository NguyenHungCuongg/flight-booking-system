package vn.edu.uit.flightbooking.identity.infra;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.edu.uit.flightbooking.identity.domain.PermissionEntity;

public interface PermissionRepository extends JpaRepository<PermissionEntity, String> {

	List<PermissionEntity> findAllByOrderByDisplayOrderAsc();

}
