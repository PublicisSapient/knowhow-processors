package com.publicissapient.kpidashboard.slingshot.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;

@DisplayName("MongoDBConfig Tests")
class MongoDBConfigTest {

	private static final String LOCAL_URI = "mongodb://localhost:27017/kpidashboard";
	private static final String ATLAS_URI = "mongodb+srv://cluster.example.test/kpidashboard";

	private static MongoDBConfig config(boolean useAtlas) {
		MongoDBConfig config = new MongoDBConfig();
		ReflectionTestUtils.setField(config, "useAtlasDB", useAtlas);
		ReflectionTestUtils.setField(config, "mongoDBUri", LOCAL_URI);
		ReflectionTestUtils.setField(config, "atlasUri", ATLAS_URI);
		return config;
	}

	@Test
	@DisplayName("Should use the local uri when Atlas is disabled")
	void getMongoDBUri_AtlasDisabled_ReturnsLocalUri() {
		assertEquals(LOCAL_URI, config(false).getMongoDBUri());
	}

	@Test
	@DisplayName("Should use the Atlas uri when Atlas is enabled")
	void getMongoDBUri_AtlasEnabled_ReturnsAtlasUri() {
		assertEquals(ATLAS_URI, config(true).getMongoDBUri());
	}

	@Test
	@DisplayName("Should create a client for the selected uri")
	void mongoClient_LocalUri_TargetsLocalHost() {
		try (MongoClient client = config(false).mongoClient()) {
			assertEquals(
					List.of(new ServerAddress("localhost", 27017)),
					client.getClusterDescription().getClusterSettings().getHosts());
		}
	}
}
