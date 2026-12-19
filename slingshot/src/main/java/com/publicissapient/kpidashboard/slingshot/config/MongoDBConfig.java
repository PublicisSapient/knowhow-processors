package com.publicissapient.kpidashboard.slingshot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;

@Configuration
public class MongoDBConfig {

	@Value("${mongodb.connection.atlas}")
	private boolean useAtlasDB;

	@Value("${spring.data.mongodb.uri}")
	private String mongoDBUri;

	@Value("${spring.data.mongodb.atlas.uri}")
	private String atlasUri;

	public String getMongoDBUri() {
		return useAtlasDB ? atlasUri : mongoDBUri;
	}

	@Bean
	public MongoClient mongoClient() {
		return MongoClients.create(getMongoDBUri());
	}
}
