package com.publicissapient.kpidashboard.slingshot.writer;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.bson.types.ObjectId;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotWorkflow;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotProjectRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRunRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotWorkflowRepository;
import com.publicissapient.kpidashboard.slingshot.constant.SlingshotConstants;
import com.publicissapient.kpidashboard.slingshot.mapper.SlingshotEntityMapper;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProcessor;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotScope;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;
import com.publicissapient.kpidashboard.slingshot.repository.SlingshotProcessorRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Upserts a project, its tasks, their runs and the workflows they use. Documents belong to one
 * KnowHOW project and are matched on {@code basicProjectConfigId} plus the Slingshot id, so re-runs
 * update records instead of creating duplicates, and two KnowHOW projects that use the same
 * Slingshot project keep separate data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlingshotProjectWriter implements ItemWriter<SlingshotProjectSnapshot> {

	private final SlingshotProjectRepository slingshotProjectRepository;
	private final SlingshotTaskRepository slingshotTaskRepository;
	private final SlingshotTaskRunRepository slingshotTaskRunRepository;
	private final SlingshotWorkflowRepository slingshotWorkflowRepository;
	private final SlingshotProcessorRepository slingshotProcessorRepository;
	private final SlingshotEntityMapper slingshotEntityMapper;

	@Override
	public void write(Chunk<? extends SlingshotProjectSnapshot> chunk) {
		if (chunk.isEmpty()) {
			return;
		}
		ObjectId processorId = getProcessorId();
		// snapshots are written one after the other, so a Slingshot project configured twice for the
		// same
		// KnowHOW project finds the documents of the first one and updates them
		for (SlingshotProjectSnapshot snapshot : chunk.getItems()) {
			write(
					snapshot,
					new SlingshotScope(
							processorId, snapshot.basicProjectConfigId(), snapshot.projectToolConfigId()));
		}
	}

	private void write(SlingshotProjectSnapshot snapshot, SlingshotScope scope) {
		List<SlingshotWorkflow> workflows = saveWorkflows(snapshot.workflows(), scope);
		List<SlingshotTask> tasks =
				saveTasks(snapshot.tasks().stream().map(SlingshotTaskSnapshot::task).toList(), scope);
		List<SlingshotTaskRun> runs =
				saveRuns(snapshot.tasks().stream().flatMap(task -> task.runs().stream()).toList(), scope);
		saveProject(snapshot, scope);

		log.info(
				"Saved slingshot project {} with {} task(s), {} run(s) and {} workflow(s)",
				snapshot.project().getId(),
				tasks.size(),
				runs.size(),
				workflows.size());
	}

	private ObjectId getProcessorId() {
		SlingshotProcessor processor =
				slingshotProcessorRepository.findByProcessorName(SlingshotConstants.PROCESSOR_NAME);
		return processor == null ? null : processor.getId();
	}

	private List<SlingshotWorkflow> saveWorkflows(
			List<SlingshotWorkflowDto> workflowDtos, SlingshotScope scope) {
		Map<String, SlingshotWorkflowDto> workflowsById =
				latestById(workflowDtos, SlingshotWorkflowDto::getId);
		if (workflowsById.isEmpty()) {
			return List.of();
		}
		Map<String, SlingshotWorkflow> existing =
				firstById(
						slingshotWorkflowRepository.findByBasicProjectConfigIdAndWorkflowIdIn(
								scope.basicProjectConfigId(), workflowsById.keySet()),
						SlingshotWorkflow::getWorkflowId);

		List<SlingshotWorkflow> workflows =
				workflowsById.values().stream()
						.map(
								workflow ->
										slingshotEntityMapper.toWorkflowEntity(
												workflow,
												existing.getOrDefault(workflow.getId(), new SlingshotWorkflow()),
												scope))
						.toList();
		return slingshotWorkflowRepository.saveAll(workflows);
	}

	private List<SlingshotTask> saveTasks(List<SlingshotTaskDto> taskDtos, SlingshotScope scope) {
		Map<String, SlingshotTaskDto> tasksById = latestById(taskDtos, SlingshotTaskDto::getId);
		if (tasksById.isEmpty()) {
			return List.of();
		}
		Map<String, SlingshotTask> existing =
				firstById(
						slingshotTaskRepository.findByBasicProjectConfigIdAndTaskIdIn(
								scope.basicProjectConfigId(), tasksById.keySet()),
						SlingshotTask::getTaskId);

		List<SlingshotTask> tasks =
				tasksById.values().stream()
						.map(
								task ->
										slingshotEntityMapper.toTaskEntity(
												task, existing.getOrDefault(task.getId(), new SlingshotTask()), scope))
						.toList();
		return slingshotTaskRepository.saveAll(tasks);
	}

	private List<SlingshotTaskRun> saveRuns(List<SlingshotTaskRunDto> runDtos, SlingshotScope scope) {
		Map<String, SlingshotTaskRunDto> runsById = latestById(runDtos, SlingshotTaskRunDto::getId);
		if (runsById.isEmpty()) {
			return List.of();
		}
		Map<String, SlingshotTaskRun> existing =
				firstById(
						slingshotTaskRunRepository.findByBasicProjectConfigIdAndRunIdIn(
								scope.basicProjectConfigId(), runsById.keySet()),
						SlingshotTaskRun::getRunId);

		List<SlingshotTaskRun> runs =
				runsById.values().stream()
						.map(
								run ->
										slingshotEntityMapper.toTaskRunEntity(
												run, existing.getOrDefault(run.getId(), new SlingshotTaskRun()), scope))
						.toList();
		return slingshotTaskRunRepository.saveAll(runs);
	}

	private void saveProject(SlingshotProjectSnapshot snapshot, SlingshotScope scope) {
		String projectId = snapshot.project().getId();
		Map<String, SlingshotProject> existing =
				firstById(
						slingshotProjectRepository.findByBasicProjectConfigIdAndProjectIdIn(
								scope.basicProjectConfigId(), List.of(projectId)),
						SlingshotProject::getProjectId);

		slingshotProjectRepository.save(
				slingshotEntityMapper.toProjectEntity(
						snapshot.project(), existing.getOrDefault(projectId, new SlingshotProject()), scope));
	}

	/** Indexes incoming items by id; when an id repeats, the last item wins. */
	private static <T> Map<String, T> latestById(
			Collection<? extends T> items, Function<T, String> id) {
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
