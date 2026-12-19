package com.publicissapient.kpidashboard.slingshot.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;

@DisplayName("Slingshot snapshot record Tests")
class SlingshotSnapshotTest {

	private final SlingshotTaskDto task = SlingshotTaskDto.builder().id("task-1").build();

	@Test
	@DisplayName("Should treat missing tasks, runs and workflows as empty lists")
	void snapshots_NullCollections_DefaultToEmptyLists() {
		SlingshotProjectSnapshot snapshot =
				new SlingshotProjectSnapshot(
						new ObjectId(), new ObjectId(), new SlingshotProjectDto(), null, null);

		assertTrue(snapshot.tasks().isEmpty());
		assertTrue(snapshot.workflows().isEmpty());
		assertTrue(new SlingshotTaskSnapshot(task, null).runs().isEmpty());
	}

	@Test
	@DisplayName("Should copy the given lists so later changes do not leak into the snapshot")
	void snapshots_MutableInput_AreDefensivelyCopied() {
		List<SlingshotTaskSnapshot> tasks = new ArrayList<>();
		List<SlingshotTaskRunDto> runs = new ArrayList<>();
		List<SlingshotWorkflowDto> workflows = new ArrayList<>();
		runs.add(new SlingshotTaskRunDto());
		workflows.add(new SlingshotWorkflowDto());
		SlingshotTaskSnapshot taskSnapshot = new SlingshotTaskSnapshot(task, runs);
		tasks.add(taskSnapshot);
		SlingshotProjectSnapshot projectSnapshot =
				new SlingshotProjectSnapshot(
						new ObjectId(), new ObjectId(), new SlingshotProjectDto(), tasks, workflows);

		tasks.clear();
		runs.clear();
		workflows.clear();

		assertEquals(List.of(taskSnapshot), projectSnapshot.tasks());
		assertEquals(1, taskSnapshot.runs().size());
		assertEquals(1, projectSnapshot.workflows().size());
		assertThrows(
				UnsupportedOperationException.class, () -> projectSnapshot.tasks().add(taskSnapshot));
		assertThrows(UnsupportedOperationException.class, () -> taskSnapshot.runs().clear());
		assertThrows(UnsupportedOperationException.class, () -> projectSnapshot.workflows().clear());
	}
}
