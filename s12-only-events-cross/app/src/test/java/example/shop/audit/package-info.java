/** Test-only slice that allows no dependency on another slice. */
@ApplicationModule(allowedDependencies = {})
package example.shop.audit;

import org.springframework.modulith.ApplicationModule;
