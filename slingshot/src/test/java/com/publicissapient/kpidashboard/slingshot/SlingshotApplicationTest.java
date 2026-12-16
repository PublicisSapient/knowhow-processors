package com.publicissapient.kpidashboard.slingshot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;

@DisplayName("SlingshotApplication Tests")
class SlingshotApplicationTest {

	@Test
	@DisplayName("Should create an in-memory database holding the Spring Batch schema")
	void dataSource_Created_ContainsBatchSchema() {
		DataSource dataSource = new SlingshotApplication().dataSource();
		try {
			Integer jobInstances =
					new JdbcTemplate(dataSource)
							.queryForObject("SELECT COUNT(*) FROM BATCH_JOB_INSTANCE", Integer.class);

			assertEquals(0, jobInstances);
		} finally {
			((EmbeddedDatabase) dataSource).shutdown();
		}
	}
}
