package com.aquasentinel.serviceconsommation.exception;

// 503 : un service appele (Building) ne repond pas
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message) { super(message); }
}
