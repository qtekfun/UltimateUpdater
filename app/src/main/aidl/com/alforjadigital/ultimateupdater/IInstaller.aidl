// SPDX-License-Identifier: GPL-3.0-or-later
package com.alforjadigital.ultimateupdater;

interface IInstaller {
    /** Reserved by Shizuku: ends the process. */
    void destroy() = 16777114;

    /** Opens the system installer on a downloaded file. Returns null, or what went wrong. */
    String open(String uri) = 1;
}
