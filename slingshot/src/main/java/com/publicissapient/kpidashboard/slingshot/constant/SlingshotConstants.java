package com.publicissapient.kpidashboard.slingshot.constant;

public final class SlingshotConstants {

	/**
	 * Name of this processor's document in the processor collection. Tool configs and trace logs keep
	 * the tool name, ProcessorConstants.SLINGSHOT.
	 */
	public static final String PROCESSOR_NAME = "slingshot-processor";

	public static final String JOB_NAME = "fetchSlingshotDataJob";

	/** Job parameter holding the KnowHOW basic project config id. */
	public static final String JOB_PARAM_PROJECT_ID = "projectId";

	public static final String JOB_PARAM_CURRENT_TIME = "currentTime";

	private SlingshotConstants() {}
}
