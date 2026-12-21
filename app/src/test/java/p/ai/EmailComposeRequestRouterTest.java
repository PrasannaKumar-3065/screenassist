package p.ai;

import static org.junit.Assert.*;

import org.junit.Test;

public final class EmailComposeRequestRouterTest {
    @Test public void explicitGmailComposeAndAttachmentRequestsUseStructuredRoute() {
        assertTrue(EmailComposeRequestRouter.shouldUseStructuredTool("Prepare a job application email in Gmail and attach my resume", "Answer"));
        assertTrue(EmailComposeRequestRouter.shouldUseStructuredTool("Draft email using my CV as an attachment", "Draft email or reply"));
        assertTrue(EmailComposeRequestRouter.shouldUseStructuredTool("Open the email app and compose a reply", "Answer"));
        assertTrue(EmailComposeRequestRouter.shouldUseStructuredTool("Write an application email in Gmail", "Answer"));
    }

    @Test public void ordinaryQuestionsAndTextDraftsStayOnNormalRoute() {
        assertFalse(EmailComposeRequestRouter.shouldUseStructuredTool("What is the email address listed in my resume?", "Answer"));
        assertFalse(EmailComposeRequestRouter.shouldUseStructuredTool("Draft an email reply in chat", "Draft email or reply"));
        assertFalse(EmailComposeRequestRouter.shouldUseStructuredTool("Summarize the email policy", "Summarize documents"));
        assertFalse(EmailComposeRequestRouter.shouldUseStructuredTool("Prepare a generic note", "Answer"));
    }
}
