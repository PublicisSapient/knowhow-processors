package com.publicissapient.kpidashboard.slingshot.model;

import java.util.List;

import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

public record SlingshotTaskSnapshot(SlingshotTaskDto task, List<SlingshotTaskRunDto> runs) {

	public SlingshotTaskSnapshot {
		runs = runs == null ? List.of() : List.copyOf(runs);
	}
}
