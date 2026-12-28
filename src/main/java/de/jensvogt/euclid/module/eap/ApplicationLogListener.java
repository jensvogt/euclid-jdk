package de.jensvogt.euclid.module.eap;

import de.jensvogt.euclid.dto.eap.model.LogBatch;
import de.jensvogt.euclid.dto.eap.model.LogsAck;

/**
 * Called as frames arrive on an {@link ApplicationLogStream}.
 * <p>
 * The order is fixed by the gateway: {@link #onAck} first, naming the instances covered, then for
 * each available instance its backlog - one or more {@link #onLog} batches, the last with
 * {@link LogBatch#backlogEnd()} set - and then its live output for as long as the stream is open.
 * A refused subscription is {@link #onError} instead of an ack, and the stream is of no further
 * use.
 * <p>
 * Every method is called on the websocket's reading thread, which must not be blocked: the next
 * frame is not read until the method returns, and a connection that is not read falls behind until
 * the gateway starts dropping output (see {@link #onLag}). Anything slow belongs on a thread of the
 * listener's own.
 */
public interface ApplicationLogListener {

    /**
     * The subscription was accepted.
     *
     * @param ack the subscription's ID and the instances it covers
     */
    default void onAck(LogsAck ack) {
    }

    /**
     * A batch of one instance's output arrived.
     *
     * @param batch the lines, and which instance and part of the stream they belong to
     */
    default void onLog(LogBatch batch) {
    }

    /**
     * The gateway dropped output because this connection was not reading it fast enough. Unlike an
     * event subscription there is nothing to go back and fetch: the lines are gone from this
     * stream, though they are still in the application's log files.
     *
     * @param dropped how many frames were dropped
     */
    default void onLag(long dropped) {
    }

    /**
     * The gateway refused the subscription, or failed while serving it.
     *
     * @param status  the HTTP-style status: 401 for an unknown principal, 403 for a caller who is
     *                not an administrator, 404 for an unknown application or instance, 400 for a
     *                frame the gateway could not parse, 500 for a failure on its side
     * @param message the gateway's explanation
     */
    default void onError(int status, String message) {
    }

    /**
     * The connection ended - closed by either side, or failed. Called once, and nothing is called
     * after it.
     *
     * @param statusCode the websocket close code, or -1 when the connection failed rather than
     *                   being closed
     * @param reason     the close reason, or the failure's message
     */
    default void onClosed(int statusCode, String reason) {
    }
}
