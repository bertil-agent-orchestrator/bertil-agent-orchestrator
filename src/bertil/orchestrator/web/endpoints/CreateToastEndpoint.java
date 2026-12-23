package bertil.orchestrator.web.endpoints;

import bertil.orchestrator.desktopnotification.DesktopNotificationService;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.web.AbstractEndpoint;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "create-toast": shows a toast, a small window in the bottom right corner of the screen; POST { "title", "text", "silent"?, "persistent"? }.
public class CreateToastEndpoint extends AbstractEndpoint {

    private final SystemTrayService systemTrayService;

    // Takes the service whose tray icon shows the toasts.
    public CreateToastEndpoint(SystemTrayService systemTrayService) {
        this.systemTrayService = systemTrayService;
    }

    // "silent" is "true" for a toast without the system's alert sound, or "false" (the default) for one with it.
    // "persistent" is "true" for a toast that stays until the user clicks it, or "false" (the default) for one that closes by itself after a few seconds.
    // Answers "ok" once the toast is on its way to the screen. A missing title or text, a "silent" or "persistent" that isn't "true" or "false", or a machine without a screen, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        DesktopNotificationService.ToastTitle title = new DesktopNotificationService.ToastTitle(requestData.getPostData("title", "The title is missing."));
        DesktopNotificationService.ToastText text = new DesktopNotificationService.ToastText(requestData.getPostData("text", "The text is missing."));
        Boolean silent = requestData.getOptionalPostDataAsBoolean("silent");
        Boolean persistent = requestData.getOptionalPostDataAsBoolean("persistent");

        // The title and text check their own lengths, inside showToast
        this.systemTrayService.showToast(title, text, silent != null && silent, persistent != null && persistent);

        output.send200String("ok");

    }

}
