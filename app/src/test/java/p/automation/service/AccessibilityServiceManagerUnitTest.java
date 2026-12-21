package p.automation.service;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AccessibilityServiceManagerUnitTest {
    private static final String EXPECTED="p.agent.automation.debug/p.automation.service.ScreenAgentAccessibilityService";

    @Test public void enabledServiceSettingMatchesExactFlattenedComponent() {
        assertTrue(AccessibilityServiceManager.settingContainsComponent(EXPECTED,EXPECTED));
        assertTrue(AccessibilityServiceManager.settingContainsComponent(
                "other.app/other.Service:"+EXPECTED,EXPECTED));
    }

    @Test public void missingOrSimilarComponentsDoNotMatch() {
        assertFalse(AccessibilityServiceManager.settingContainsComponent(null,EXPECTED));
        assertFalse(AccessibilityServiceManager.settingContainsComponent("",EXPECTED));
        assertFalse(AccessibilityServiceManager.settingContainsComponent(
                "p.agent.automation.debug/p.automation.service.OtherService",EXPECTED));
        assertFalse(AccessibilityServiceManager.settingContainsComponent(
                "p.agent.automation.debug/p.automation.service.ScreenAgentAccessibilityService.extra",EXPECTED));
    }
}
