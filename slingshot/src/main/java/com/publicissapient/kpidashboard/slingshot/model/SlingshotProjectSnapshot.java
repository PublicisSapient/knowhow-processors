package com.publicissapient.kpidashboard.slingshot.model;

import java.util.List;

import org.bson.types.ObjectId;

import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;

/** Everything fetched from Slingshot for one configured project; output of the processor. */
public record SlingshotProjectSnapshot(
		ObjectId basicProjectConfigId,
		ObjectId projectToolConfigId,
		SlingshotProjectDto project,
		List<SlingshotTaskSnapshot> tasks,
		List<SlingshotWorkflowDto> workflows) {

	public SlingshotProjectSnapshot {
		tasks = tasks == null ? List.of() : List.copyOf(tasks);
		workflows = workflows == null ? List.of() : List.copyOf(workflows);
	}
}
