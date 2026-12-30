package com.competitorpulse.apify;

/** A failed call or run; the message is shown to people. */
public class ApifyException extends RuntimeException {

    public ApifyException(String message) {
        super(message);
    }
}
