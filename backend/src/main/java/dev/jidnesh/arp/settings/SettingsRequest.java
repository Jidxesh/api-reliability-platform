package dev.jidnesh.arp.settings;

import jakarta.validation.constraints.Size;

/** A blank or null webhook URL removes the webhook. */
public record SettingsRequest(@Size(max = 2048) String webhookUrl) {
}
