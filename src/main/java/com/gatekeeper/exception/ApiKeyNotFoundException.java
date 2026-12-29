package com.gatekeeper.exception;

public class ApiKeyNotFoundException extends RuntimeException {

    public ApiKeyNotFoundException(Long id) {
        super("API key " + id + " not found");
    }
}
