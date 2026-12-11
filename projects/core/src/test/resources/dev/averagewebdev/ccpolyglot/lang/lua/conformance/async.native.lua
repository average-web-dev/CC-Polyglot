-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local a, b = async.run(delay, "a"), async.run(delay, "b")
reply({ async.await(a), async.await(b) })
