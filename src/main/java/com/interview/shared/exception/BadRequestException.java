package com.interview.shared.exception;

public class BadRequestException extends DomainException {
    public BadRequestException(String message) { super(message); }
}
