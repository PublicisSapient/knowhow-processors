package com.publicissapient.kpidashboard.slingshot.model;

import com.publicissapient.kpidashboard.common.constant.ProcessorType;
import com.publicissapient.kpidashboard.common.model.generic.Processor;
import com.publicissapient.kpidashboard.slingshot.constant.SlingshotConstants;

public class SlingshotProcessor extends Processor {

    public static SlingshotProcessor prototype() {
        SlingshotProcessor protoType = new SlingshotProcessor();
        protoType.setProcessorName(SlingshotConstants.PROCESSOR_NAME);
        protoType.setOnline(true);
        protoType.setActive(true);
        protoType.setLastSuccess(false);
        protoType.setUpdatedTime(System.currentTimeMillis());
        protoType.setProcessorType(ProcessorType.AI_DATA);
        return protoType;
    }

}
