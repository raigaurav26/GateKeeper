package com.gatekeeper.exception;

/**
 * Thrown when a login attempt fails. The message is the same for an unknown
 * username and a wrong password so the response does not reveal which admin
 * accounts exist.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid username or password");
    }
}
