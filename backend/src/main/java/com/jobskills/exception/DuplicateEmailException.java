package com.jobskills.exception;

/**
 * A registration attempt used an email address that is already taken.
 *
 * <p>It is a distinct type so the API can answer 409 with one message whether the
 * clash was found by the pre-check or by the UNIQUE constraint during a race,
 * instead of reporting the same condition as 400 in one case and 409 in another.
 */
public class DuplicateEmailException extends RuntimeException {

    public static final String MESSAGE = "Email already registered.";

    public DuplicateEmailException() {
        super(MESSAGE);
    }
}
