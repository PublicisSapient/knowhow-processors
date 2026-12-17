package com.publicissapient.kpidashboard.slingshot.writer;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectSnapshot;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.runDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.snapshot;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.taskDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.taskSnapshot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.item.Chunk;

import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotProject;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTask;
import com.publicissapient.kpidashboard.common.model.slingshot.SlingshotTaskRun;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotProjectRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRepository;
import com.publicissapient.kpidashboard.common.repository.slingshot.SlingshotTaskRunRepository;
import com.publicissapient.kpidashboard.slingshot.mapper.SlingshotEntityMapper;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProjectWriter Tests")
class SlingshotProjectWriterTest {

	@Mock private SlingshotProjectRepository projectRepository;
	@Mock private SlingshotTaskRepository taskRepository;
	@Mock private SlingshotTaskRunRepository runRepository;

	@Captor private ArgumentCaptor<List<SlingshotProject>> projectsCaptor;
	@Captor private ArgumentCaptor<List<SlingshotTask>> tasksCaptor;
	@Captor private ArgumentCaptor<List<SlingshotTaskRun>> runsCaptor;

	private SlingshotProjectWriter writer;

	@BeforeEach
	void setUp() {
		writer =
				new SlingshotProjectWriter(
						projectRepository, taskRepository, runRepository, new SlingshotEntityMapper());
	}

	private void givenNoExistingDocuments() {
		when(taskRepository.findByTaskIdIn(anyCollection())).thenReturn(List.of());
		when(projectRepository.findByProjectIdIn(anyCollection())).thenReturn(List.of());
	}

	/** Mimics Mongo: assigns ids to new documents and returns what was saved. */
	private void givenTaskSaveAssignsIds() {
		when(taskRepository.saveAll(anyList()))
				.thenAnswer(
						invocation -> {
							List<SlingshotTask> tasks = invocation.getArgument(0);
							tasks.stream()
									.filter(task -> task.getId() == null)
									.forEach(task -> task.setId(new ObjectId()));
							return tasks;
						});
	}

	private static SlingshotTask existingTask(String taskId, String name) {
		SlingshotTask task = new SlingshotTask();
		task.setId(new ObjectId());
		task.setTaskId(taskId);
		task.setTaskName(name);
		return task;
	}

	private static SlingshotProject existingProject(String projectId, String name) {
		SlingshotProject project = new SlingshotProject();
		project.setId(new ObjectId());
		project.setProjectId(projectId);
		project.setName(name);
		return project;
	}

	private static SlingshotTaskRun existingRun(String runId, String status) {
		SlingshotTaskRun run = new SlingshotTaskRun();
		run.setId(new ObjectId());
		run.setRunId(runId);
		run.setStatus(status);
		return run;
	}

	@Test
	@DisplayName("Should do nothing for an empty chunk")
	void write_EmptyChunk_SavesNothing() {
		writer.write(new Chunk<>());

		verifyNoInteractions(projectRepository, taskRepository, runRepository);
	}

	@Test
	@DisplayName("Should insert new tasks first and reference them from the new project")
	void write_NewProjectWithTasks_InsertsTasksThenProject() {
		givenNoExistingDocuments();
		givenTaskSaveAssignsIds();

		writer.write(
				Chunk.of(
						snapshot(
								projectDto("project-1", "knowhow-test"),
								taskDto("task-1", "Default"),
								taskDto("task-2", "Solid check"))));

		InOrder inOrder = inOrder(taskRepository, projectRepository);
		inOrder.verify(taskRepository).saveAll(tasksCaptor.capture());
		inOrder.verify(projectRepository).saveAll(projectsCaptor.capture());
		List<SlingshotTask> savedTasks = tasksCaptor.getValue();
		assertEquals(List.of("task-1", "task-2"), savedTasks.stream().map(SlingshotTask::getTaskId).toList());
		assertEquals(
				List.of("Default", "Solid check"), savedTasks.stream().map(SlingshotTask::getTaskName).toList());

		assertEquals(1, projectsCaptor.getValue().size());
		SlingshotProject savedProject = projectsCaptor.getValue().get(0);
		assertNull(savedProject.getId());
		assertEquals("project-1", savedProject.getProjectId());
		assertEquals("knowhow-test", savedProject.getName());
		assertEquals(savedTasks, savedProject.getSlingshotTaskList());
		savedProject.getSlingshotTaskList().forEach(task -> assertNotNull(task.getId()));
		verifyNoInteractions(runRepository);
	}

	@Test
	@DisplayName("Should update existing project and task documents in place")
	void write_ExistingDocuments_UpdatesThemInPlace() {
		SlingshotTask task = existingTask("task-1", "old task name");
		SlingshotProject project = existingProject("project-1", "old project name");
		when(taskRepository.findByTaskIdIn(anyCollection())).thenReturn(List.of(task));
		when(projectRepository.findByProjectIdIn(anyCollection())).thenReturn(List.of(project));
		givenTaskSaveAssignsIds();
		ObjectId taskId = task.getId();
		ObjectId projectId = project.getId();

		writer.write(
				Chunk.of(snapshot(projectDto("project-1", "renamed project"), taskDto("task-1", "renamed task"))));

		verify(taskRepository).saveAll(tasksCaptor.capture());
		verify(projectRepository).saveAll(projectsCaptor.capture());
		assertSame(task, tasksCaptor.getValue().get(0));
		assertEquals(taskId, task.getId());
		assertEquals("renamed task", task.getTaskName());
		assertSame(project, projectsCaptor.getValue().get(0));
		assertEquals(projectId, project.getId());
		assertEquals("renamed project", project.getName());
		assertEquals(List.of(task), project.getSlingshotTaskList());
	}

	@Test
	@DisplayName("Should keep only the latest snapshot when a project appears twice in a chunk")
	void write_SameProjectTwice_SavesLatestSnapshotOnce() {
		givenNoExistingDocuments();
		givenTaskSaveAssignsIds();

		writer.write(
				Chunk.of(
						snapshot(projectDto("project-1", "first"), taskDto("task-1", "Default")),
						snapshot(projectDto("project-1", "second"), taskDto("task-2", "Solid check"))));

		verify(projectRepository).findByProjectIdIn(List.of("project-1"));
		verify(taskRepository).saveAll(tasksCaptor.capture());
		verify(projectRepository).saveAll(projectsCaptor.capture());
		assertEquals(List.of("task-2"), tasksCaptor.getValue().stream().map(SlingshotTask::getTaskId).toList());
		assertEquals(1, projectsCaptor.getValue().size());
		assertEquals("second", projectsCaptor.getValue().get(0).getName());
	}

	@Test
	@DisplayName("Should save a task shared by two projects once and reference it from both")
	void write_TaskSharedByTwoProjects_SavesItOnce() {
		givenNoExistingDocuments();
		givenTaskSaveAssignsIds();

		writer.write(
				Chunk.of(
						snapshot(projectDto("project-1", "one"), taskDto("task-1", "first copy")),
						snapshot(projectDto("project-2", "two"), taskDto("task-1", "second copy"))));

		verify(taskRepository).findByTaskIdIn(Set.of("task-1"));
		verify(taskRepository).saveAll(tasksCaptor.capture());
		verify(projectRepository).saveAll(projectsCaptor.capture());
		List<SlingshotTask> savedTasks = tasksCaptor.getValue();
		assertEquals(1, savedTasks.size());
		assertEquals("second copy", savedTasks.get(0).getTaskName());
		assertEquals(2, projectsCaptor.getValue().size());
		projectsCaptor.getValue().forEach(project -> assertEquals(savedTasks, project.getSlingshotTaskList()));
	}

	@Test
	@DisplayName("Should save a project without tasks and leave the task collection alone")
	void write_ProjectWithoutTasks_SavesOnlyTheProject() {
		when(projectRepository.findByProjectIdIn(anyCollection())).thenReturn(List.of());

		writer.write(Chunk.of(snapshot(projectDto("project-1", "knowhow-test"))));

		verifyNoInteractions(taskRepository, runRepository);
		verify(projectRepository).saveAll(projectsCaptor.capture());
		assertTrue(projectsCaptor.getValue().get(0).getSlingshotTaskList().isEmpty());
	}

	@Test
	@DisplayName("Should update the first match when duplicate documents already exist")
	void write_DuplicateExistingDocuments_UpdatesFirstMatch() {
		SlingshotTask firstTask = existingTask("task-1", "first");
		SlingshotTask duplicateTask = existingTask("task-1", "duplicate");
		SlingshotProject firstProject = existingProject("project-1", "first");
		SlingshotProject duplicateProject = existingProject("project-1", "duplicate");
		SlingshotTaskRun firstRun = existingRun("run-1", "running");
		SlingshotTaskRun duplicateRun = existingRun("run-1", "running");
		when(taskRepository.findByTaskIdIn(anyCollection())).thenReturn(List.of(firstTask, duplicateTask));
		when(projectRepository.findByProjectIdIn(anyCollection()))
				.thenReturn(List.of(firstProject, duplicateProject));
		when(runRepository.findByRunIdIn(anyCollection())).thenReturn(List.of(firstRun, duplicateRun));
		givenTaskSaveAssignsIds();

		writer.write(
				Chunk.of(
						projectSnapshot(
								projectDto("project-1", "knowhow-test"),
								taskSnapshot(taskDto("task-1", "Default"), runDto("run-1", "task-1", "completed")))));

		verify(taskRepository).saveAll(tasksCaptor.capture());
		verify(projectRepository).saveAll(projectsCaptor.capture());
		verify(runRepository).saveAll(runsCaptor.capture());
		assertEquals(List.of(firstTask), tasksCaptor.getValue());
		assertEquals(List.of(firstProject), projectsCaptor.getValue());
		assertEquals(List.of(firstRun), runsCaptor.getValue());
	}

	@Test
	@DisplayName("Should insert the runs of every task, linked to their task and project")
	void write_TasksWithRuns_InsertsEveryRun() {
		givenNoExistingDocuments();
		givenTaskSaveAssignsIds();
		when(runRepository.findByRunIdIn(anyCollection())).thenReturn(List.of());
		SlingshotTaskRunDto finishedRun = runDto("run-1", "task-1", "completed");
		finishedRun.setProjectId("project-1");

		writer.write(
				Chunk.of(
						projectSnapshot(
								projectDto("project-1", "knowhow-test"),
								taskSnapshot(
										taskDto("task-1", "Default"), finishedRun, runDto("run-2", "task-1", "failed")),
								taskSnapshot(
										taskDto("task-2", "Solid check"), runDto("run-3", "task-2", "running")))));

		verify(runRepository).findByRunIdIn(Set.of("run-1", "run-2", "run-3"));
		verify(runRepository).saveAll(runsCaptor.capture());
		List<SlingshotTaskRun> savedRuns = runsCaptor.getValue();
		assertEquals(
				List.of("run-1", "run-2", "run-3"),
				savedRuns.stream().map(SlingshotTaskRun::getRunId).toList());
		assertEquals(
				List.of("task-1", "task-1", "task-2"),
				savedRuns.stream().map(SlingshotTaskRun::getTaskId).toList());
		assertEquals(
				List.of("completed", "failed", "running"),
				savedRuns.stream().map(SlingshotTaskRun::getStatus).toList());
		assertEquals("project-1", savedRuns.get(0).getProjectId());
		savedRuns.forEach(run -> assertNull(run.getId()));
	}

	@Test
	@DisplayName("Should update a stored run in place, for example once it has finished")
	void write_StoredRun_IsUpdatedInPlace() {
		givenNoExistingDocuments();
		givenTaskSaveAssignsIds();
		SlingshotTaskRun storedRun = existingRun("run-1", "running");
		ObjectId storedId = storedRun.getId();
		when(runRepository.findByRunIdIn(anyCollection())).thenReturn(List.of(storedRun));

		writer.write(
				Chunk.of(
						projectSnapshot(
								projectDto("project-1", "knowhow-test"),
								taskSnapshot(taskDto("task-1", "Default"), runDto("run-1", "task-1", "completed")))));

		verify(runRepository).saveAll(runsCaptor.capture());
		assertEquals(List.of(storedRun), runsCaptor.getValue());
		assertEquals(storedId, storedRun.getId());
		assertEquals("completed", storedRun.getStatus());
	}

	@Test
	@DisplayName("Should save a run reported twice in a chunk once, with its latest state")
	void write_SameRunReportedTwice_SavesLatestStateOnce() {
		givenNoExistingDocuments();
		givenTaskSaveAssignsIds();
		when(runRepository.findByRunIdIn(anyCollection())).thenReturn(List.of());

		writer.write(
				Chunk.of(
						projectSnapshot(
								projectDto("project-1", "one"),
								taskSnapshot(taskDto("task-1", "Default"), runDto("run-1", "task-1", "running"))),
						projectSnapshot(
								projectDto("project-2", "two"),
								taskSnapshot(taskDto("task-1", "Default"), runDto("run-1", "task-1", "completed")))));

		verify(runRepository).saveAll(runsCaptor.capture());
		assertEquals(1, runsCaptor.getValue().size());
		assertEquals("completed", runsCaptor.getValue().get(0).getStatus());
	}
}
