package com.publicissapient.kpidashboard.slingshot.reader;

import static com.publicissapient.kpidashboard.slingshot.support.SlingshotFixtures.toolConfig;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.publicissapient.kpidashboard.common.constant.ProcessorConstants;
import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.repository.application.ProjectToolConfigRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("SlingshotToolConfigReader Tests")
class SlingshotToolConfigReaderTest {

	private static final ObjectId BASIC_PROJECT_CONFIG_ID = new ObjectId();

	@Mock private ProjectToolConfigRepository projectToolConfigRepository;

	private SlingshotToolConfigReader reader;

	@BeforeEach
	void setUp() {
		reader =
				new SlingshotToolConfigReader(
						projectToolConfigRepository, BASIC_PROJECT_CONFIG_ID.toHexString());
	}

	private void givenToolConfigs(ProjectToolConfig... toolConfigs) {
		when(projectToolConfigRepository.findByToolNameAndBasicProjectConfigId(
						ProcessorConstants.SLINGSHOT, BASIC_PROJECT_CONFIG_ID))
				.thenReturn(Arrays.asList(toolConfigs));
	}

	@Test
	@DisplayName("Should return each slingshot tool config once, then signal the end of data")
	void read_ValidToolConfigs_ReturnsEachThenNull() {
		ProjectToolConfig first = toolConfig(BASIC_PROJECT_CONFIG_ID, new ObjectId(), "project-1");
		ProjectToolConfig second = toolConfig(BASIC_PROJECT_CONFIG_ID, new ObjectId(), "project-2");
		givenToolConfigs(first, second);

		assertSame(first, reader.read());
		assertSame(second, reader.read());
		assertNull(reader.read());
		assertNull(reader.read());
		verify(projectToolConfigRepository, times(1))
				.findByToolNameAndBasicProjectConfigId(ProcessorConstants.SLINGSHOT, BASIC_PROJECT_CONFIG_ID);
	}

	@Test
	@DisplayName("Should skip tool configs without a connection or a slingshot project id")
	void read_IncompleteToolConfigs_AreSkipped() {
		ProjectToolConfig valid = toolConfig(BASIC_PROJECT_CONFIG_ID, new ObjectId(), "project-1");
		givenToolConfigs(
				null,
				toolConfig(BASIC_PROJECT_CONFIG_ID, null, "project-2"),
				toolConfig(BASIC_PROJECT_CONFIG_ID, new ObjectId(), "  "),
				toolConfig(BASIC_PROJECT_CONFIG_ID, new ObjectId(), null),
				valid);

		assertSame(valid, reader.read());
		assertNull(reader.read());
	}

	@Test
	@DisplayName("Should signal the end of data straight away when nothing is configured")
	void read_NoToolConfigs_ReturnsNull() {
		givenToolConfigs();

		assertNull(reader.read());
	}
}
