package com.aquasentinel.gateway.loadbalancer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.EmptyResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.loadbalancer.core.NoopServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class WeightedLoadBalancer implements ReactorServiceInstanceLoadBalancer {

    private final ObjectProvider<ServiceInstanceListSupplier> supplierProvider;
    private final String serviceId;
    private final Map<String, Integer> currentWeights = new ConcurrentHashMap<>();

    public WeightedLoadBalancer(ObjectProvider<ServiceInstanceListSupplier> supplierProvider,
                                String serviceId) {
        this.supplierProvider = supplierProvider;
        this.serviceId = serviceId;
    }

    @Override
    public Mono<Response<ServiceInstance>> choose(Request request) {
        ServiceInstanceListSupplier supplier =
                supplierProvider.getIfAvailable(NoopServiceInstanceListSupplier::new);
        return supplier.get(request).next().map(this::select);
    }

    private synchronized Response<ServiceInstance> select(List<ServiceInstance> instances) {
        if (instances.isEmpty()) {
            return new EmptyResponse();
        }
        int total = 0;
        ServiceInstance best = null;
        int bestCurrent = Integer.MIN_VALUE;

        for (ServiceInstance instance : instances) {
            int weight = weightOf(instance);
            total += weight;
            int current = currentWeights.merge(key(instance), weight, Integer::sum);
            if (current > bestCurrent) {
                bestCurrent = current;
                best = instance;
            }
        }
        currentWeights.merge(key(best), -total, Integer::sum);
        System.out.println("[WeightedLB] " + serviceId + " -> " + best.getHost() + ":" + best.getPort());
        return new DefaultResponse(best);
    }

    private int weightOf(ServiceInstance instance) {
        try {
            return Math.max(1, Integer.parseInt(instance.getMetadata().getOrDefault("weight", "1")));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private String key(ServiceInstance instance) {
        return instance.getHost() + ":" + instance.getPort();
    }
}