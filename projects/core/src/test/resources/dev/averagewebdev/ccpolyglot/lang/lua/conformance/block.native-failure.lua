-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local ok, e = pcall(conformance.delayFail)
if ok then fail("the call did not fail") end
reply(e.code)
