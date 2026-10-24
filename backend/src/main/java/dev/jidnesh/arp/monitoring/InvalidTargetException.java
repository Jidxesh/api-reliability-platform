package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.exception.BadRequestException;

public class InvalidTargetException extends BadRequestException {

    public InvalidTargetException(String message) {
        super(message);
    }
}
