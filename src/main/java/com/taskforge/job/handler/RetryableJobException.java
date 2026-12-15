package com.taskforge.job.handler;

public class RetryableJobException extends RuntimeException {

    public RetryableJobException(String message) {
        super(message);
    }
}