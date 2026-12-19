package com.publicissapient.kpidashboard.slingshot.writer;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.runDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.taskDto;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.item.Chunk;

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
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotWorkflowDto;
import com.publicissapient.kpidashboard.slingshot.repository.SlingshotProcessorRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProjectWriter Tests")
class SlingshotProjectWriterTest {

	private final ObjectId processorId = new ObjectId();
	private final ObjectId basicProjectConfigId = new ObjectId();
	private final ObjectId projectToolConfigId = new ObjectId();

	@Mock private SlingshotProjectRepository projectRepository;
	@Mock private SlingshotTaskRepository taskRepository;
	@Mock private SlingshotTaskRunRepository runRepository;
	@Mock private SlingshotWorkflowRepository workflowRepository;
	@Mock private SlingshotProcessorRepository processorRepository;

	@Captor private ArgumentCaptor<List<SlingshotTask>> tasksCaptor;
	@Captor private ArgumentCaptor<List<SlingshotTaskRun>> runsCaptor;
	@Captor private ArgumentCaptor<List<SlingshotWorkflow>> workflowsCaptor;
	@Captor private ArgumentCaptor<SlingshotProject> projectCaptor;

	private SlingshotProjectWriter writer;

	@BeforeEach
	void setUp() {
		SlingshotProcessor processor = SlingshotProcessor.prototype();
		processor.setId(processorId);
		lenient()
				.when(processorRepository.findByProcessorName(SlingshotConstants.PROCESSOR_NAME))
				.thenReturn(processor);
		// repositories return what they are asked to save, like a real save would
		lenient()
				.when(taskRepository.saveAll(anyList()))
				.thenAnswer(invocation -> invocation.getArgument(0));
		lenient()
				.when(runRepository.saveAll(anyList()))
				.thenAnswer(invocation -> invocation.getArgument(0));
		lenient()
				.when(workflowRepository.saveAll(anyList()))
				.thenAnswer(invocation -> invocation.getArgument(0));
		writer =
				new SlingshotProjectWriter(
						projectRepository,
						taskRepository,
						runRepository,
						workflowRepository,
						processorRepository,
						new SlingshotEntityMapper());
	}

	private SlingshotProjectSnapshot snapshotOf(
			ObjectId basicProjectId,
			SlingshotProjectDto project,
			List<SlingshotTaskSnapshot> tasks,
			List<SlingshotWorkflowDto> workflows) {
		return new SlingshotProjectSnapshot(
				basicProjectId, projectToolConfigId, project, tasks, workflows);
	}

	private SlingshotProjectSnapshot snapshotOf(
			SlingshotProjectDto project, List<SlingshotTaskSnapshot> tasks) {
		return snapshotOf(basicProjectConfigId, project, tasks, List.of());
	}

	private void givenNoExistingDocuments() {
		lenient()
				.when(taskRepository.findByBasicProjectConfigIdAndTaskIdIn(any(), anyCollection()))
				.thenReturn(List.of());
		lenient()
				.when(runRepository.findByBasicProjectConfigIdAndRunIdIn(any(), anyCollection()))
				.thenReturn(List.of());
		lenient()
				.when(workflowRepository.findByBasicProjectConfigIdAndWorkflowIdIn(any(), anyCollection()))
				.thenReturn(List.of());
		lenient()
				.when(projectRepository.findByBasicProjectConfigIdAndProjectIdIn(any(), anyCollection()))
				.thenReturn(List.of());
	}

	private static ObjectId any() {
		return org.mockito.ArgumentMatchers.any(ObjectId.class);
	}

	@Test
	@DisplayName("Should do nothing for an empty chunk")
	void write_EmptyChunk_SavesNothing() {
		writer.write(new Chunk<>());

		verifyNoInteractions(projectRepository, taskRepository, runRepository, workflowRepository);
	}

	@Test
	@DisplayName("Should save a new project, its tasks and runs, all tied to the KnowHOW project")
	void write_NewProject_SavesEverythingWithScope() {
		givenNoExistingDocuments();
		SlingshotTaskRunDto run = runDto("run-1", "task-1", "completed");
		run.setProjectId("project-1");
		SlingshotTaskDto task = taskDto("task-1", "Default");
		task.setProjectId("project-1");

		writer.write(
				Chunk.of(
						snapshotOf(
								projectDto("project-1", "knowhow-test"),
								List.of(new SlingshotTaskSnapshot(task, List.of(run))))));

		verify(projectRepository).save(projectCaptor.capture());
		verify(taskRepository).saveAll(tasksCaptor.capture());
		verify(runRepository).saveAll(runsCaptor.capture());
		SlingshotProject project = projectCaptor.getValue();
		SlingshotTask savedTask = tasksCaptor.getValue().get(0);
		SlingshotTaskRun savedRun = runsCaptor.getValue().get(0);
		assertNull(project.getId());
		assertEquals("project-1", project.getProjectId());
		assertEquals("knowhow-test", project.getName());
		assertEquals("task-1", savedTask.getTaskId());
		assertEquals("project-1", savedTask.getProjectId());
		assertEquals("run-1", savedRun.getRunId());
		assertEquals("task-1", savedRun.getTaskId());
		assertEquals("project-1", savedRun.getProjectId());
		for (ObjectId[] ids :
				List.of(
						new ObjectId[] {
							project.getProcessorId(),
							project.getBasicProjectConfigId(),
							project.getProjectToolConfigId()
						},
						new ObjectId[] {
							savedTask.getProcessorId(),
							savedTask.getBasicProjectConfigId(),
							savedTask.getProjectToolConfigId()
						},
						new ObjectId[] {
							savedRun.getProcessorId(),
							savedRun.getBasicProjectConfigId(),
							savedRun.getProjectToolConfigId()
						})) {
			assertEquals(processorId, ids[0]);
			assertEquals(basicProjectConfigId, ids[1]);
			assertEquals(projectToolConfigId, ids[2]);
		}
	}

	@Test
	@DisplayName(
			"Should look documents up within the KnowHOW project, so other projects are untouched")
	void write_ExistingLookups_AreScopedToTheKnowHowProject() {
		givenNoExistingDocuments();

		writer.write(
				Chunk.of(
						snapshotOf(
								projectDto("project-1", "knowhow-test"),
								List.of(
										new SlingshotTaskSnapshot(
												taskDto("task-1", "Default"),
												List.of(runDto("run-1", "task-1", "running")))))));

		verify(projectRepository)
				.findByBasicProjectConfigIdAndProjectIdIn(basicProjectConfigId, List.of("project-1"));
		verify(taskRepository)
				.findByBasicProjectConfigIdAndTaskIdIn(basicProjectConfigId, Set.of("task-1"));
		verify(runRepository)
				.findByBasicProjectConfigIdAndRunIdIn(basicProjectConfigId, Set.of("run-1"));
	}

	@Test
	@DisplayName(
			"Should keep separate documents when two KnowHOW projects use the same Slingshot project")
	void write_SameSlingshotProjectForTwoKnowHowProjects_KeepsSeparateDocuments() {
		ObjectId otherBasicProjectConfigId = new ObjectId();
		givenNoExistingDocuments();

		writer.write(
				Chunk.of(
						snapshotOf(
								basicProjectConfigId,
								projectDto("project-1", "one"),
								List.of(new SlingshotTaskSnapshot(taskDto("task-1", "Default"), List.of())),
								List.of()),
						snapshotOf(
								otherBasicProjectConfigId,
								projectDto("project-1", "one"),
								List.of(new SlingshotTaskSnapshot(taskDto("task-1", "Default"), List.of())),
								List.of())));

		verify(projectRepository, org.mockito.Mockito.times(2)).save(projectCaptor.capture());
		List<SlingshotProject> savedProjects = projectCaptor.getAllValues();
		assertNotEquals(savedProjects.get(0), savedProjects.get(1));
		assertEquals(basicProjectConfigId, savedProjects.get(0).getBasicProjectConfigId());
		assertEquals(otherBasicProjectConfigId, savedProjects.get(1).getBasicProjectConfigId());
		verify(taskRepository)
				.findByBasicProjectConfigIdAndTaskIdIn(basicProjectConfigId, Set.of("task-1"));
		verify(taskRepository)
				.findByBasicProjectConfigIdAndTaskIdIn(otherBasicProjectConfigId, Set.of("task-1"));
	}

	@Test
	@DisplayName(
			"Should update stored documents in place, so saving the same data again adds no duplicates")
	void write_ExistingDocuments_UpdatesThemInPlace() {
		SlingshotProject project = new SlingshotProject();
		project.setId(new ObjectId());
		project.setProjectId("project-1");
		project.setName("old project name");
		SlingshotTask task = new SlingshotTask();
		task.setId(new ObjectId());
		task.setTaskId("task-1");
		SlingshotTaskRun run = new SlingshotTaskRun();
		run.setId(new ObjectId());
		run.setRunId("run-1");
		run.setStatus("running");
		SlingshotWorkflow workflow = new SlingshotWorkflow();
		workflow.setId(new ObjectId());
		workflow.setWorkflowId("workflow-1");
		givenNoExistingDocuments();
		when(projectRepository.findByBasicProjectConfigIdAndProjectIdIn(any(), anyCollection()))
				.thenReturn(List.of(project));
		when(taskRepository.findByBasicProjectConfigIdAndTaskIdIn(any(), anyCollection()))
				.thenReturn(List.of(task));
		when(runRepository.findByBasicProjectConfigIdAndRunIdIn(any(), anyCollection()))
				.thenReturn(List.of(run));
		when(workflowRepository.findByBasicProjectConfigIdAndWorkflowIdIn(any(), anyCollection()))
				.thenReturn(List.of(workflow));
		ObjectId projectDocId = project.getId();
		ObjectId runDocId = run.getId();

		writer.write(
				Chunk.of(
						snapshotOf(
								basicProjectConfigId,
								projectDto("project-1", "renamed project"),
								List.of(
										new SlingshotTaskSnapshot(
												taskDto("task-1", "renamed task"),
												List.of(runDto("run-1", "task-1", "completed")))),
								List.of(SlingshotWorkflowDto.builder().id("workflow-1").name("Flow").build()))));

		verify(projectRepository).save(projectCaptor.capture());
		verify(taskRepository).saveAll(tasksCaptor.capture());
		verify(runRepository).saveAll(runsCaptor.capture());
		verify(workflowRepository).saveAll(workflowsCaptor.capture());
		assertSame(project, projectCaptor.getValue());
		assertEquals(projectDocId, project.getId());
		assertEquals("renamed project", project.getName());
		assertSame(task, tasksCaptor.getValue().get(0));
		assertEquals("renamed task", task.getTaskName());
		assertSame(run, runsCaptor.getValue().get(0));
		assertEquals(runDocId, run.getId());
		assertEquals("completed", run.getStatus());
		assertSame(workflow, workflowsCaptor.getValue().get(0));
		assertEquals("Flow", workflow.getName());
	}

	@Test
	@DisplayName("Should save the workflows used by the project, tied to the KnowHOW project")
	void write_Workflows_AreSavedWithScope() {
		givenNoExistingDocuments();
		SlingshotWorkflowDto dto =
				SlingshotWorkflowDto.builder()
						.id("workflow-1")
						.name("Java SOLID Compliance Review Workflow")
						.version(4)
						.build();
		dto.setNodeTypes(List.of("control-start", "llm", "control-end"));

		writer.write(
				Chunk.of(
						snapshotOf(
								basicProjectConfigId, projectDto("project-1", "p"), List.of(), List.of(dto))));

		verify(workflowRepository).saveAll(workflowsCaptor.capture());
		SlingshotWorkflow saved = workflowsCaptor.getValue().get(0);
		assertEquals("workflow-1", saved.getWorkflowId());
		assertEquals("Java SOLID Compliance Review Workflow", saved.getName());
		assertEquals(List.of("control-start", "llm", "control-end"), saved.getNodeTypes());
		assertEquals(basicProjectConfigId, saved.getBasicProjectConfigId());
		assertEquals(projectToolConfigId, saved.getProjectToolConfigId());
		assertEquals(processorId, saved.getProcessorId());
	}

	@Test
	@DisplayName(
			"Should save a project without tasks, runs or workflows and leave those collections alone")
	void write_ProjectWithoutChildren_SavesOnlyTheProject() {
		givenNoExistingDocuments();

		writer.write(Chunk.of(snapshotOf(projectDto("project-1", "knowhow-test"), List.of())));

		verify(projectRepository).save(projectCaptor.capture());
		verifyNoInteractions(taskRepository, runRepository, workflowRepository);
		assertEquals("project-1", projectCaptor.getValue().getProjectId());
	}

	@Test
	@DisplayName("Should update the first match when duplicate documents already exist")
	void write_DuplicateExistingDocuments_UpdatesFirstMatch() {
		SlingshotTask firstTask = new SlingshotTask();
		firstTask.setId(new ObjectId());
		firstTask.setTaskId("task-1");
		SlingshotTask duplicateTask = new SlingshotTask();
		duplicateTask.setId(new ObjectId());
		duplicateTask.setTaskId("task-1");
		givenNoExistingDocuments();
		when(taskRepository.findByBasicProjectConfigIdAndTaskIdIn(any(), anyCollection()))
				.thenReturn(List.of(firstTask, duplicateTask));

		writer.write(
				Chunk.of(
						snapshotOf(
								projectDto("project-1", "knowhow-test"),
								List.of(new SlingshotTaskSnapshot(taskDto("task-1", "Default"), List.of())))));

		verify(taskRepository).saveAll(tasksCaptor.capture());
		assertEquals(List.of(firstTask), tasksCaptor.getValue());
	}

	@Test
	@DisplayName("Should save a run reported twice for one task once, with its latest state")
	void write_SameRunReportedTwice_SavesLatestStateOnce() {
		givenNoExistingDocuments();

		writer.write(
				Chunk.of(
						snapshotOf(
								projectDto("project-1", "one"),
								List.of(
										new SlingshotTaskSnapshot(
												taskDto("task-1", "Default"),
												List.of(
														runDto("run-1", "task-1", "running"),
														runDto("run-1", "task-1", "completed")))))));

		verify(runRepository).saveAll(runsCaptor.capture());
		assertEquals(1, runsCaptor.getValue().size());
		assertEquals("completed", runsCaptor.getValue().get(0).getStatus());
	}

	@Test
	@DisplayName("Should still save when the processor document is not registered yet")
	void write_ProcessorNotRegistered_SavesWithoutProcessorId() {
		givenNoExistingDocuments();
		when(processorRepository.findByProcessorName(SlingshotConstants.PROCESSOR_NAME))
				.thenReturn(null);

		writer.write(Chunk.of(snapshotOf(projectDto("project-1", "knowhow-test"), List.of())));

		verify(projectRepository).save(projectCaptor.capture());
		assertNull(projectCaptor.getValue().getProcessorId());
		assertEquals(basicProjectConfigId, projectCaptor.getValue().getBasicProjectConfigId());
	}
}
