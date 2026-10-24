/**
 * BeCom's API for phone apps written in Java (docs/app-api.md §3.2, §4.5): the same design as Lua apps', checked by
 * the compiler. Mods compile against BeCom's {@code -api} jar; the API's checks are BeCom's own rules, so it runs
 * with BeCom loaded.
 */
@API(owner = "becom", provides = "becomapi", apiVersion = "1")
package com.enn3developer.becom.api;

import cpw.mods.fml.common.API;
