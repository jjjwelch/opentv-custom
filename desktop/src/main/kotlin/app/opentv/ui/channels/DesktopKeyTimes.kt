/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import app.opentv.desktop.DesktopKeys

/*
 * What Android tells about a held button. Java says nothing of the kind, so DesktopKeys keeps count
 * of the key that is down; these read it for the event being handled.
 */
internal val Any.repeatCount: Int get() = DesktopKeys.repeats
internal val Any.isLongPress: Boolean get() = DesktopKeys.repeats > 0
internal val Any.downTime: Long get() = DesktopKeys.downAt
internal val Any.eventTime: Long get() = DesktopKeys.eventAt
