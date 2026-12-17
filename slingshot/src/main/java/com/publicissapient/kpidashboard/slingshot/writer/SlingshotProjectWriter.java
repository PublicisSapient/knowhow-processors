package com.publicissapient.kpidashboard.slingshot.writer;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotProjectRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRunRepository;
import com.publicissapient.kpidashboard.slingshot.mapper.SlingshotEntityMapper;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Upserts projects, their tasks and the tasks' runs. Existing documents are matched on the
 * Slingshot ids (projectId, taskId, runId), so re-runs update records instead of creating
 * duplicates.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlingshotProjectWriter implements ItemWriter<SlingshotProjectSnapshot> {

	private final SlingshotProjectRepository slingshotProjectRepository;
	private final SlingshotTaskRepository slingshotTaskRepository;
	private final SlingshotTaskRunRepository slingshotTaskRunRepository;
	private final SlingshotEntityMapper slingshotEntityMapper;

	@Override
	public void write(Chunk<? extends SlingshotProjectSnapshot> chunk) {
		// the same slingshot project can be configured more than once
		Map<String, SlingshotProjectSnapshot> snapshotsByProjectId =
				latestById(chunk.getItems(), snapshot -> snapshot.project().getId());
		if (snapshotsByProjectId.isEmpty()) {
			return;
		}
		Collection<SlingshotProjectSnapshot> snapshots = snapshotsByProjectId.values();
		List<SlingshotTaskSnapshot> taskSnapshots =
				snapshots.stream().flatMap(snapshot -> snapshot.tasks().stream()).toList();

		// tasks are saved before projects, which reference their generated ids
		Map<String, SlingshotTask> savedTasks =
				saveTasks(taskSnapshots.stream().map(SlingshotTaskSnapshot::task).toList());
		List<SlingshotTaskRun> savedRuns =
				saveRuns(taskSnapshots.stream().flatMap(task -> task.runs().stream()).toList());
		List<SlingshotProject> savedProjects = saveProjects(snapshots, savedTasks);

		log.info(
				"Saved {} slingshot project(s), {} task(s) and {} run(s)",
				savedProjects.size(),
				savedTasks.size(),
				savedRuns.size());
	}

	private Map<String, SlingshotTask> saveTasks(List<SlingshotTaskDto> taskDtos) {
		Map<String, SlingshotTaskDto> tasksById = latestById(taskDtos, SlingshotTaskDto::getId);
		if (tasksById.isEmpty()) {
			return Map.of();
		}
		Map<String, SlingshotTask> existingTasks =
				firstById(
						slingshotTaskRepository.findByTaskIdIn(tasksById.keySet()), SlingshotTask::getTaskId);

		List<SlingshotTask> tasks =
				tasksById.values().stream()
						.map(
								task ->
										slingshotEntityMapper.toTaskEntity(
												task, existingTasks.getOrDefault(task.getId(), new SlingshotTask())))
						.toList();
		return firstById(slingshotTaskRepository.saveAll(tasks), SlingshotTask::getTaskId);
	}

	private List<SlingshotTaskRun> saveRuns(List<SlingshotTaskRunDto> runDtos) {
		Map<String, SlingshotTaskRunDto> runsById = latestById(runDtos, SlingshotTaskRunDto::getId);
		if (runsById.isEmpty()) {
			return List.of();
		}
		Map<String, SlingshotTaskRun> existingRuns =
				firstById(
						slingshotTaskRunRepository.findByRunIdIn(runsById.keySet()),
						SlingshotTaskRun::getRunId);

		List<SlingshotTaskRun> runs =
				runsById.values().stream()
						.map(
								run ->
										slingshotEntityMapper.toTaskRunEntity(
												run, existingRuns.getOrDefault(run.getId(), new SlingshotTaskRun())))
						.toList();
		return slingshotTaskRunRepository.saveAll(runs);
	}

	private List<SlingshotProject> saveProjects(
			Collection<SlingshotProjectSnapshot> snapshots, Map<String, SlingshotTask> savedTasks) {
		List<String> projectIds = snapshots.stream().map(snapshot -> snapshot.project().getId()).toList();
		Map<String, SlingshotProject> existingProjects =
				firstById(
						slingshotProjectRepository.findByProjectIdIn(projectIds),
						SlingshotProject::getProjectId);

		List<SlingshotProject> projects =
				snapshots.stream()
						.map(
								snapshot -> {
									SlingshotProject project =
											slingshotEntityMapper.toProjectEntity(
													snapshot.project(),
													existingProjects.getOrDefault(
															snapshot.project().getId(), new SlingshotProject()));
									project.setSlingshotTaskList(
											snapshot.tasks().stream()
													.map(task -> savedTasks.get(task.task().getId()))
													.filter(Objects::nonNull)
													.toList());
									return project;
								})
						.toList();
		return slingshotProjectRepository.saveAll(projects);
	}

	/** Indexes incoming items by id; when an id repeats, the last item wins. */
	private static <T> Map<String, T> latestById(Collection<? extends T> items, Function<T, String> id) {
		Map<String, T> itemsById = new LinkedHashMap<>();
		items.forEach(item -> itemsById.put(id.apply(item), item));
		return itemsById;
	}

	/** Indexes stored documents by id; if a duplicate already exists, the first one is kept. */
	private static <T> Map<String, T> firstById(Collection<T> documents, Function<T, String> id) {
		Map<String, T> documentsById = new LinkedHashMap<>();
		documents.forEach(document -> documentsById.putIfAbsent(id.apply(document), document));
		return documentsById;
	}
}
