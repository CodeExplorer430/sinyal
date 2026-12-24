package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;

/**
 * One way to hand a message to the outside world. Implementations run off the FX
 * thread, report expected failures as a {@link SendOutcome} and never retry.
 */
public interface SmsGateway {

    SendOutcome send(SendRequest request);
}
