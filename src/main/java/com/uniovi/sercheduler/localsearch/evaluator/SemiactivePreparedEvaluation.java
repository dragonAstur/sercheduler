package com.uniovi.sercheduler.localsearch.evaluator;

import com.uniovi.sercheduler.dto.InstanceData;
import com.uniovi.sercheduler.service.TaskSchedule;

import java.util.HashMap;
import java.util.Map;

public final class SemiactivePreparedEvaluation {
    final Map<String, TaskSchedule> originalSchedule;
    final Map<String, TaskSchedule> overrides = new HashMap<>();
    final Map<String, Integer> taskIndexes = new HashMap<>();
    final Map<String, Integer> hostIndexes = new HashMap<>();
    final double[] taskEndTimes;
    final double[] hostAvailable;

    SemiactivePreparedEvaluation(Map<String, TaskSchedule> originalSchedule, InstanceData instanceData) {
        this.originalSchedule = originalSchedule;
        for (String task : instanceData.workflow().keySet())
            taskIndexes.put(task, taskIndexes.size());
        for (String host : instanceData.hosts().keySet())
            hostIndexes.put(host, hostIndexes.size());
        taskEndTimes = new double[taskIndexes.size()];
        hostAvailable = new double[hostIndexes.size()];
    }
}
