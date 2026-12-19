package com.publicissapient.kpidashboard.slingshot.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.bson.types.ObjectId;

import com.publicissapient.kpidashboard.common.constant.ProcessorConstants;
import com.publicissapient.kpidashboard.common.model.application.ProjectToolConfig;
import com.publicissapient.kpidashboard.common.model.processortool.ProcessorToolConnection;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotProjectSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.SlingshotTaskSnapshot;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotProjectDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskDto;
import com.publicissapient.kpidashboard.slingshot.model.dto.SlingshotTaskRunDto;

/** Builders for the objects most tests need. */
public final class SlingshotFixtures {

	private SlingshotFixtures() {}

	/** Reads a file from {@code src/test/resources/slingshot}. */
	public static String resource(String name) {
		try (InputStream in = SlingshotFixtures.class.getResourceAsStream("/slingshot/" + name)) {
			if (in == null) {
				throw new IllegalArgumentException("Missing test resource /slingshot/" + name);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static ProcessorToolConnection toolConfig(
			ObjectId basicProjectConfigId, ObjectId connectionId, String slingshotProjectId) {
		ProcessorToolConnection toolConnection = new ProcessorToolConnection();
		toolConnection.setId(new ObjectId());
		toolConnection.setToolName(ProcessorConstants.SLINGSHOT);
		toolConnection.setBasicProjectConfigId(basicProjectConfigId);
		toolConnection.setConnectionId(connectionId);
		toolConnection.setProjectId(slingshotProjectId);
		return toolConnection;
	}

	public static ProjectToolConfig projectToolConfig(
			ObjectId basicProjectConfigId, ObjectId connectionId, String slingshotProjectId) {
		ProjectToolConfig toolConfig = new ProjectToolConfig();
		toolConfig.setId(new ObjectId());
		toolConfig.setToolName(ProcessorConstants.SLINGSHOT);
		toolConfig.setBasicProjectConfigId(basicProjectConfigId);
		toolConfig.setConnectionId(connectionId);
		toolConfig.setProjectId(slingshotProjectId);
		return toolConfig;
	}

	public static SlingshotProjectDto projectDto(String id, String name) {
		return SlingshotProjectDto.builder().id(id).name(name).build();
	}

	public static SlingshotTaskDto taskDto(String id, String name) {
		return SlingshotTaskDto.builder().id(id).name(name).build();
	}

	public static SlingshotTaskRunDto runDto(String id, String taskId, String status) {
		return SlingshotTaskRunDto.builder().id(id).taskId(taskId).status(status).build();
	}

	public static SlingshotTaskSnapshot taskSnapshot(
			SlingshotTaskDto task, SlingshotTaskRunDto... runs) {
		return new SlingshotTaskSnapshot(task, List.of(runs));
	}

	public static SlingshotProjectSnapshot projectSnapshot(
			SlingshotProjectDto project, SlingshotTaskSnapshot... tasks) {
		return new SlingshotProjectSnapshot(
				new ObjectId(), new ObjectId(), project, List.of(tasks), List.of());
	}

	/** Snapshot of a project whose tasks have no runs. */
	public static SlingshotProjectSnapshot snapshot(
			SlingshotProjectDto project, SlingshotTaskDto... tasks) {
		List<SlingshotTaskSnapshot> taskSnapshots =
				Arrays.stream(tasks).map(task -> new SlingshotTaskSnapshot(task, List.of())).toList();
		return new SlingshotProjectSnapshot(
				new ObjectId(), new ObjectId(), project, taskSnapshots, List.of());
	}
}
