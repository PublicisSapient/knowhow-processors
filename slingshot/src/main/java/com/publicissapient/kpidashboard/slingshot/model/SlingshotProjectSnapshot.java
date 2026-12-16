package com.publicissapient.kpidashboard.slingshot.model;

import java.util.List;

import org.bson.types.ObjectId;

import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;

/** Everything fetched from Slingshot for one configured project; output of the processor. */
public record SlingshotProjectSnapshot(ObjectId basicProjectConfigId, SlingshotProjectDto project,
		List<SlingshotTaskSnapshot> tasks) {

	public SlingshotProjectSnapshot {
		tasks = tasks == null ? List.of() : List.copyOf(tasks);
	}
}
