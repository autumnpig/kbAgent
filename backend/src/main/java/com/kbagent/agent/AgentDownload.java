package com.kbagent.agent;

import java.time.Instant;

public record AgentDownload(String fileName, String url, Instant expiresAt) { }
