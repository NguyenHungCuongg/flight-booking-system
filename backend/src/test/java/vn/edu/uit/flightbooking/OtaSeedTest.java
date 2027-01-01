package vn.edu.uit.flightbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.common.Role;

/** Kiểm tra bộ seed dev hoàn chỉnh V100–V107 sau nâng cấp OTA (spec §4.2). */
@IntegrationTest
@Transactional
@Sql({ "classpath:db/seed/V100__seed_airports.sql", "classpath:db/seed/V101__seed_airlines.sql",
		"classpath:db/seed/V102__seed_fare_families.sql", "classpath:db/seed/V103__seed_baggage_options.sql",
		"classpath:db/seed/V104__seed_vouchers.sql", "classpath:db/seed/V105__seed_accounts.sql",
		"classpath:db/seed/V106__seed_flights.sql", "classpath:db/seed/V107__seed_ota_upgrade.sql" })
class OtaSeedTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Test
	void seedsOtaCommissionMultipliersBasePriceAirlineVouchersAndAccountant() throws Exception {
		var admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN).session();

		mvc.perform(get("/api/admin/airlines").session(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.code == 'VN')].commissionRate").value(5.0))
			.andExpect(jsonPath("$[?(@.code == 'VJ')].commissionRate").value(4.0))
			.andExpect(jsonPath("$[?(@.code == 'QH')].commissionRate").value(6.0))
			.andExpect(jsonPath("$[?(@.code == 'SQ')].commissionRate").value(7.0))
			.andExpect(jsonPath("$[?(@.code == 'TG')].commissionRate").value(6.5));

		mvc.perform(get("/api/admin/vouchers").session(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].code", containsInAnyOrder("WELCOME10", "SALE100K", "VN150K", "VJ100K")))
			.andExpect(jsonPath("$[?(@.code == 'WELCOME10')].fundedBy").value("AGENCY"))
			.andExpect(jsonPath("$[?(@.code == 'VN150K')].fundedBy").value("AIRLINE"))
			.andExpect(jsonPath("$[?(@.code == 'VN150K')].airlineCode").value("VN"))
			.andExpect(jsonPath("$[?(@.code == 'VJ100K')].fundedBy").value("AIRLINE"))
			.andExpect(jsonPath("$[?(@.code == 'VJ100K')].airlineCode").value("VJ"));

		assertThat(jdbc.sql("SELECT count(*) FROM flights WHERE airline_code IN ('VN','VJ','QH','SQ','TG') AND base_price IS NULL")
			.query(Long.class)
			.single()).isZero();
		assertThat(jdbc.sql("SELECT count(*) FROM fare_families WHERE airline_code = 'VN' AND benefits IS NOT NULL")
			.query(Long.class)
			.single()).isEqualTo(4);

		var accountant = TestUsers.login(mvc, "accountant@demo.local", "Demo@1234");
		mvc.perform(get("/api/me").session(accountant))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.roleCode").value("ACCOUNTANT"))
			.andExpect(jsonPath("$.permissions", containsInAnyOrder("REPORT_VIEW", "BOOKING_MANAGE")));
	}

}
