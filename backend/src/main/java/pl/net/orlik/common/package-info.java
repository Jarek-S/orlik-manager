/**
 * Shared types used by all modules: domain errors, time ({@link java.time.Clock}), identifiers.
 * Open module — other modules may use any of its packages.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package pl.net.orlik.common;

import org.springframework.modulith.ApplicationModule;
