package com.publicissapient.kpidashboard.slingshot.processor;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.projectDto;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.snapshot;
import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.toolConfig;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.exception.SlingshotException;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.service.SlingshotProjectDataService;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotProjectProcessor Tests")
class SlingshotProjectProcessorTest {

	@Mock private SlingshotProjectDataService slingshotProjectDataService;

	@InjectMocks private SlingshotProjectProcessor processor;

	private final ProcessorToolConnection toolConfig =
			toolConfig(new ObjectId(), new ObjectId(), "project-1");

	@Test
	@DisplayName("Should return the snapshot fetched for the tool config")
	void process_ToolConfig_ReturnsFetchedSnapshot() {
		SlingshotProjectSnapshot snapshot = snapshot(projectDto("project-1", "knowhow-test"));
		when(slingshotProjectDataService.fetchProjectData(toolConfig)).thenReturn(snapshot);

		assertSame(snapshot, processor.process(toolConfig));
	}

	@Test
	@DisplayName("Should let fetch failures through so the skip policy can count them")
	void process_FetchFails_PropagatesException() {
		SlingshotException failure = new SlingshotException("No usable slingshot token");
		when(slingshotProjectDataService.fetchProjectData(toolConfig)).thenThrow(failure);

		assertSame(
				failure, assertThrows(SlingshotException.class, () -> processor.process(toolConfig)));
	}
}
