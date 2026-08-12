package com.kbagent.agent;

import java.time.Instant;

record AgentTaskJob(long id, String taskId, int runVersion, int attempts, Instant nextAttemptAt) { }
