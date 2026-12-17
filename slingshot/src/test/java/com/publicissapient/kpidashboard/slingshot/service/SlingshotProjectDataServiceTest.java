package com.publicissapient.kpidashboard.slingshot.service;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.taskDto;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.model.connection.Connection;
import com.publicissapient.kpidashboard.common.repository.connection.ConnectionRepository;
import com.publicissapient.kpidashboard.common.service.AesEncryptionService;
import com.publicissapient.kpidashboard.slingshot.client.SlingshotApiClient;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;
import com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProjectDataService Tests")
class SlingshotProjectDataServiceTest {

	private static final String AES_KEY = "test-aes-key";
	private static final String ENCRYPTED_TOKEN = "encrypted-token";
	private static final String TOKEN = "plain-token";

	@Mock private SlingshotApiClient slingshotApiClient;
	@Mock private ConnectionRepository connectionRepository;
	@Mock private AesEncryptionService aesEncryptionService;

	private final ObjectId connectionId = new ObjectId();
	private final ProjectToolConfig toolConfig =
			SlingshotFixtures.toolConfig(new ObjectId(), connectionId, "project-1");

	private SlingshotProjectDataService service;

	@BeforeEach
	void setUp() {
		service =
				new SlingshotProjectDataService(
						slingshotApiClient, connectionRepository, aesEncryptionService, AES_KEY);
	}

	private void givenStoredToken(String password) {
		Connection connection = new Connection();
		connection.setId(connectionId);
		connection.setPassword(password);
		when(connectionRepository.findById(connectionId)).thenReturn(Optional.of(connection));
	}

	private void givenDecryptableToken() {
		givenStoredToken(ENCRYPTED_TOKEN);
		when(aesEncryptionService.decrypt(ENCRYPTED_TOKEN, AES_KEY)).thenReturn(TOKEN);
	}

	@Test
	@DisplayName("Should fetch the project, its tasks and each task's runs with the decrypted token")
	void fetchProjectData_ValidConnection_ReturnsSnapshot() {
		givenDecryptableToken();
		SlingshotProjectDto project = projectDto("project-1", "knowhow-test");
		SlingshotTaskDto defaultTask = taskDto("task-1", "Default");
		SlingshotTaskDto solidCheck = taskDto("task-2", "Solid check");
		SlingshotTaskRunDto run = SlingshotTaskRunDto.builder().id("run-1").taskId("task-1").build();
		when(slingshotApiClient.getProject(TOKEN, "project-1")).thenReturn(project);
		when(slingshotApiClient.getProjectTasks(TOKEN, "project-1"))
				.thenReturn(List.of(defaultTask, solidCheck));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of(run));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-2")).thenReturn(List.of());

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConfig);

		assertEquals(toolConfig.getBasicProjectConfigId(), snapshot.basicProjectConfigId());
		assertSame(project, snapshot.project());
		assertEquals(
				List.of(
						new SlingshotTaskSnapshot(defaultTask, List.of(run)),
						new SlingshotTaskSnapshot(solidCheck, List.of())),
				snapshot.tasks());
	}

	@Test
	@DisplayName("Should ignore tasks without an id instead of requesting their runs")
	void fetchProjectData_TasksWithoutId_AreIgnored() {
		givenDecryptableToken();
		SlingshotTaskDto task = taskDto("task-1", "Default");
		when(slingshotApiClient.getProject(TOKEN, "project-1"))
				.thenReturn(projectDto("project-1", "knowhow-test"));
		when(slingshotApiClient.getProjectTasks(TOKEN, "project-1"))
				.thenReturn(List.of(taskDto(null, "no id"), taskDto(" ", "blank id"), task));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1")).thenReturn(List.of());

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConfig);

		assertEquals(List.of(new SlingshotTaskSnapshot(task, List.of())), snapshot.tasks());
		verify(slingshotApiClient).getProject(TOKEN, "project-1");
		verify(slingshotApiClient).getProjectTasks(TOKEN, "project-1");
		verify(slingshotApiClient).getTaskRuns(TOKEN, "task-1");
		verifyNoMoreInteractions(slingshotApiClient);
	}

	@Test
	@DisplayName("Should leave out runs without an id, since they cannot be matched to a stored run")
	void fetchProjectData_RunsWithoutId_AreLeftOut() {
		givenDecryptableToken();
		SlingshotTaskDto task = taskDto("task-1", "Default");
		SlingshotTaskRunDto run = SlingshotTaskRunDto.builder().id("run-1").taskId("task-1").build();
		when(slingshotApiClient.getProject(TOKEN, "project-1"))
				.thenReturn(projectDto("project-1", "knowhow-test"));
		when(slingshotApiClient.getProjectTasks(TOKEN, "project-1")).thenReturn(List.of(task));
		when(slingshotApiClient.getTaskRuns(TOKEN, "task-1"))
				.thenReturn(
						List.of(new SlingshotTaskRunDto(), SlingshotTaskRunDto.builder().id(" ").build(), run));

		SlingshotProjectSnapshot snapshot = service.fetchProjectData(toolConfig);

		assertEquals(List.of(new SlingshotTaskSnapshot(task, List.of(run))), snapshot.tasks());
	}

	@Test
	@DisplayName("Should fail when the connection does not exist")
	void fetchProjectData_ConnectionNotFound_ThrowsSlingshotException() {
		when(connectionRepository.findById(connectionId)).thenReturn(Optional.empty());

		SlingshotException ex =
				assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConfig));

		assertEquals("No usable slingshot token for connection " + connectionId, ex.getMessage());
		verifyNoInteractions(aesEncryptionService, slingshotApiClient);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = " ")
	@DisplayName("Should fail when the connection has no stored token")
	void fetchProjectData_NoStoredToken_ThrowsSlingshotException(String storedToken) {
		givenStoredToken(storedToken);

		assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConfig));
		verifyNoInteractions(aesEncryptionService, slingshotApiClient);
	}

	@Test
	@DisplayName("Should fail when the stored token cannot be decrypted")
	void fetchProjectData_TokenNotDecryptable_ThrowsSlingshotException() {
		givenStoredToken(ENCRYPTED_TOKEN);
		when(aesEncryptionService.decrypt(ENCRYPTED_TOKEN, AES_KEY)).thenReturn(null);

		assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConfig));
		verifyNoInteractions(slingshotApiClient);
	}

	@Test
	@DisplayName("Should propagate API failures so the step can skip the project")
	void fetchProjectData_ApiFailure_Propagates() {
		givenDecryptableToken();
		SlingshotException failure = new SlingshotException("GET /projects/project-1 failed: HTTP 500");
		when(slingshotApiClient.getProject(TOKEN, "project-1")).thenThrow(failure);

		SlingshotException thrown =
				assertThrows(SlingshotException.class, () -> service.fetchProjectData(toolConfig));

		assertSame(failure, thrown);
		verify(slingshotApiClient, never()).getProjectTasks(anyString(), anyString());
	}
}
