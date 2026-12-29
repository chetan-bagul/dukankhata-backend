package com.dukanKhataBackend.demo.config;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Aggregate operational data only. Do not log request values or identity labels. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("prod")
public class OperationsMetrics {
    private static final Logger log = LoggerFactory.getLogger(OperationsMetrics.class);
    private final MeterRegistry meters;
    private long lastCount, lastErrors;
    private double lastMillis;

    public OperationsMetrics(MeterRegistry meters) { this.meters = meters; }

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    public void sample() {
        long count = 0, errors = 0;
        double millis = 0;
        for (var timer : meters.find("http.server.requests").timers()) {
            count += timer.count();
            millis += timer.totalTime(TimeUnit.MILLISECONDS);
            String status = timer.getId().getTag("status");
            if (status != null && status.startsWith("5")) errors += timer.count();
        }
        long requests = Math.max(0, count - lastCount);
        long failures = Math.max(0, errors - lastErrors);
        long mean = requests == 0 ? 0 : Math.max(0,Math.round((millis-lastMillis)/requests));
        lastCount=count;
        lastErrors=errors;
        lastMillis=millis;
        var pool = meters.find("hikaricp.connections.pending").gauge();
        double waiting = pool == null ? -1 : pool.value();
        Runtime rt = Runtime.getRuntime();
        long heap = 100 * (rt.totalMemory()-rt.freeMemory()) / rt.maxMemory();
        log.info("operations requests={} http5xx={} meanMs={} heapPct={} poolWaiting={}",
                requests, failures, mean, heap, waiting);
        if (failures > 0 || mean > 1000 || heap >= 85 || waiting > 0) {
            log.warn("Operations threshold crossed. Review the preceding aggregate sample.");
        }
    }
}
