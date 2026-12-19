package com.publicissapient.kpidashboard.slingshot.model;

import org.bson.types.ObjectId;

/** The KnowHOW ids every stored Slingshot document carries, so data can be scoped to a project. */
public record SlingshotScope(
		ObjectId processorId, ObjectId basicProjectConfigId, ObjectId projectToolConfigId) {}
