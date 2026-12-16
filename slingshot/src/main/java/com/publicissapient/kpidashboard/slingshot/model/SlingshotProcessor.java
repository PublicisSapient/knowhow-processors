package com.publicissapient.kpidashboard.slingshot.model;

import com.publicissapient.kpidashboard.common.constant.ProcessorConstants;
import com.publicissapient.kpidashboard.common.constant.ProcessorType;
import com.publicissapient.kpidashboard.common.model.generic.Processor;

public class SlingshotProcessor extends Processor {

    public static SlingshotProcessor prototype() {
        SlingshotProcessor protoType = new SlingshotProcessor();
        protoType.setProcessorName(ProcessorConstants.SLINGSHOT);
        protoType.setOnline(true);
        protoType.setActive(true);
        protoType.setLastSuccess(false);
        protoType.setUpdatedTime(System.currentTimeMillis());
        protoType.setProcessorType(ProcessorType.AGILE_TOOL);
        return protoType;
    }

}
