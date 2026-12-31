package com.careerradar.infrastructure.config;

public final class RabbitMqTopology {

    public static final String EXCHANGE_EVENTS = "careerradar.events";
    public static final String EXCHANGE_DLX = "careerradar.dlx";

    public static final String QUEUE_JOBS_INGESTED = "jobs.ingested.q";
    public static final String QUEUE_JOBS_INGESTED_DLQ = "jobs.ingested.dlq";
    public static final String QUEUE_JOBS_MATCHED = "jobs.matched.q";
    public static final String QUEUE_JOBS_MATCHED_DLQ = "jobs.matched.dlq";

    public static final String ROUTING_KEY_JOB_INGESTED = "job.ingested";
    public static final String ROUTING_KEY_JOB_INGESTED_DLQ = "jobs.ingested.dlq";
    public static final String ROUTING_KEY_JOB_MATCHED = "job.matched";
    public static final String ROUTING_KEY_JOB_MATCHED_DLQ = "jobs.matched.dlq";

    private RabbitMqTopology() {
    }
}
