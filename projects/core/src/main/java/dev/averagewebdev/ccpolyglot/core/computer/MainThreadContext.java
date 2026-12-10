// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptTask;
import dev.averagewebdev.ccpolyglot.core.Logging;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class MainThreadContext implements IContext {
    private static final Logger LOG = LoggerFactory.getLogger(MainThreadContext.class);
    private final Computer computer;

    MainThreadContext(Computer computer) {
        this.computer = computer;
    }

    FileSystem getFileSystem() {
        return computer.getFileSystem();
    }

    @Override
    public long issueMainThreadTask(ScriptTask task) throws ScriptException {
        final var taskID = computer.getUniqueTaskId();
        final Runnable iTask = () -> {
            try {
                var result = task.execute();
                computer.queueEvent(new CoreEvents.TaskComplete(taskID, true, result));
            } catch (ScriptException e) {
                computer.queueEvent(new CoreEvents.TaskComplete(taskID, false, e.getMessage()));
            } catch (Exception t) {
                LOG.error(Logging.JAVA_ERROR, "Error running task", t);
                computer.queueEvent(new CoreEvents.TaskComplete(taskID, false, "Java Exception Thrown: " + t));
            }
        };
        if (computer.queueMainThread(iTask)) {
            return taskID;
        } else {
            throw new ScriptException("Task limit exceeded");
        }
    }
}
