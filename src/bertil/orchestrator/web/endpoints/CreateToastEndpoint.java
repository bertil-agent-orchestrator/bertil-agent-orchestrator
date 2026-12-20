package bertil.orchestrator.web.endpoints;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.systemtray.ToastType;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.web.AbstractEndpoint;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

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
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        SystemTrayService.ToastTitle title = new SystemTrayService.ToastTitle(requestData.getPostData("title", "The title is missing."));
        SystemTrayService.ToastText text = new SystemTrayService.ToastText(requestData.getPostData("text", "The text is missing."));
        ToastType type = ToastType.fromName(StringUtil.coalesce(requestData.getOptionalPostData("type"), ToastType.NONE.name()));

        // The title and text check their own lengths, inside showToast
        this.systemTrayService.showToast(title, text, type);

        output.send200String("ok");

    }

}
