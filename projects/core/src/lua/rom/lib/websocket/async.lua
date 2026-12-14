-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `websocket/async`: `websocket` waiting in the calling task, so one task can receive while another sends; closing
--- a task that waits stops its wait (or its connection attempt).

local client = require("internal/websocket_client")

return { connect = client.connectAsync }
