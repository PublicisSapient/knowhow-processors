package com.publicissapient.kpidashboard.slingshot.writer;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotProjectRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRepository;
import com.publicissapient.kpidashboard.slingshot.mapper.SlingshotEntityMapper;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Upserts projects and their tasks, matching existing documents on the Slingshot ids
 * (projectId / taskId) so re-runs update records instead of creating duplicates. Task runs are
 * not persisted yet: there is no entity for them in knowhow-common.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlingshotProjectWriter implements ItemWriter<SlingshotProjectSnapshot> {

	private final SlingshotProjectRepository slingshotProjectRepository;
	private final SlingshotTaskRepository slingshotTaskRepository;
	private final SlingshotEntityMapper slingshotEntityMapper;

	@Override
	public void write(Chunk<? extends SlingshotProjectSnapshot> chunk) {
		// the same slingshot project can be configured more than once; the last snapshot wins
		Map<String, SlingshotProjectSnapshot> snapshotsByProjectId = new LinkedHashMap<>();
		chunk.getItems().forEach(snapshot -> snapshotsByProjectId.put(snapshot.project().getId(), snapshot));
		Collection<SlingshotProjectSnapshot> snapshots = snapshotsByProjectId.values();
		if (snapshots.isEmpty()) {
			return;
		}

		// tasks are saved first: projects reference their generated ids
		Map<String, SlingshotTask> savedTasks = saveTasks(snapshots.stream()
				.flatMap(snapshot -> snapshot.tasks().stream()).map(SlingshotTaskSnapshot::task).toList());

		Map<String, SlingshotProject> existingProjects = slingshotProjectRepository
				.findByProjectIdIn(snapshots.stream().map(snapshot -> snapshot.project().getId()).toList()).stream()
				.collect(Collectors.toMap(SlingshotProject::getProjectId, Function.identity(), (first, second) -> first));

		List<SlingshotProject> projects = snapshots.stream().map(snapshot -> {
			SlingshotProject project = slingshotEntityMapper.toProjectEntity(snapshot.project(),
					existingProjects.getOrDefault(snapshot.project().getId(), new SlingshotProject()));
			project.setSlingshotTaskList(snapshot.tasks().stream().map(task -> savedTasks.get(task.task().getId()))
					.filter(Objects::nonNull).toList());
			return project;
		}).toList();

		slingshotProjectRepository.saveAll(projects);
		log.info("Saved {} slingshot project(s) and {} task(s)", projects.size(), savedTasks.size());
	}

	private Map<String, SlingshotTask> saveTasks(List<SlingshotTaskDto> taskDtos) {
		Map<String, SlingshotTaskDto> uniqueTasks = taskDtos.stream().collect(Collectors.toMap(SlingshotTaskDto::getId,
				Function.identity(), (first, second) -> second, LinkedHashMap::new));
		if (uniqueTasks.isEmpty()) {
			return Map.of();
		}

		Map<String, SlingshotTask> existingTasks = slingshotTaskRepository.findByTaskIdIn(uniqueTasks.keySet())
				.stream().collect(Collectors.toMap(SlingshotTask::getTaskId, Function.identity(), (first, second) -> first));

		List<SlingshotTask> tasks = uniqueTasks.values().stream().map(task -> slingshotEntityMapper.toTaskEntity(task,
				existingTasks.getOrDefault(task.getId(), new SlingshotTask()))).toList();

		return slingshotTaskRepository.saveAll(tasks).stream()
				.collect(Collectors.toMap(SlingshotTask::getTaskId, Function.identity()));
	}
}
