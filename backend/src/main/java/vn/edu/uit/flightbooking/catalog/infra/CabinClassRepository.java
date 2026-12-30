package vn.edu.uit.flightbooking.catalog.infra;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.edu.uit.flightbooking.catalog.domain.CabinClassEntity;

public interface CabinClassRepository extends JpaRepository<CabinClassEntity, String> {

	List<CabinClassEntity> findByActiveTrueOrderByDisplayOrderAscCodeAsc();

	List<CabinClassEntity> findAllByOrderByDisplayOrderAscCodeAsc();

	Optional<CabinClassEntity> findByNameIgnoreCase(String name);

}
