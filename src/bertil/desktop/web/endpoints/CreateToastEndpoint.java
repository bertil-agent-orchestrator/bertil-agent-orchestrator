package bertil.desktop.web.endpoints;

import bertil.desktop.exceptions.BackendException;
import bertil.desktop.systemtray.SystemTrayService;
import bertil.desktop.systemtray.ToastType;
import bertil.desktop.utils.StringUtil;
import bertil.desktop.web.AbstractEndpoint;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

// "create-toast": shows a toast, the short notification in the bottom right corner of Windows; POST { "title", "text", "type"? }.
public class CreateToastEndpoint extends AbstractEndpoint {

    private final SystemTrayService systemTrayService;

    // Takes the service whose tray icon shows the toasts.
    public CreateToastEndpoint(SystemTrayService systemTrayService) {
        this.systemTrayService = systemTrayService;
    }

    // "type" decides the toast's icon: "NONE" (the default), "INFO", "WARNING" or "ERROR".
    // Answers "ok" once the toast is handed to the system. A missing title or text, an unknown type, or a machine without a system tray, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        String title = requestData.getPostData("title", "The title is missing.");
        String text = requestData.getPostData("text", "The text is missing.");
        ToastType type = ToastType.fromName(StringUtil.coalesce(requestData.getOptionalPostData("type"), ToastType.NONE.name()));

        this.systemTrayService.showToast(title, text, type);

        output.send200String("ok");

    }

}
