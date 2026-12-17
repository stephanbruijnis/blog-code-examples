package systemadministration.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

import com.mendix.core.Core;
import com.mendix.logging.ILogNode;
import com.mendix.systemwideinterfaces.core.IContext;
import com.mendix.systemwideinterfaces.core.ICoreAction;
import com.mendix.systemwideinterfaces.core.IMendixObject;
import com.mendix.systemwideinterfaces.core.ISession;
import com.mendix.thirdparty.org.json.JSONObject;

import communitycommons.proxies.LogLevel;

public final class ExtractContextHelper {

    // Avoid creating an instance of this utility class
    private ExtractContextHelper() {
    }

    // A default log node name, if nothing is provided
    private static final String DEFAULT_NODE = "App";

    // UserId or "system" when runnning in system context, null when it fails
    public static String getUserId(IContext context) {
        try {
            IMendixObject user = context.getCurrentUserObject();
            return user != null ? String.valueOf(user.getId().toLong()) : "system";
        } catch (Exception e) {
            Core.getLogger("ExtractContextHelper").warn("Failed to retrieve user id", e);
            return null;
        }
    }

    // SessionId as a hashed value, so it doesn't expose sensitive data
    public static String getSessionHash(IContext context) {
        ISession session = context.getSession();
        return session != null ? sha256Short(session.getId().toString()) : null;
    }

    // Elapsed execution time in MS
    public static Long getElapsedMs(IContext context) {
        long start = context.getRequestStartTime();
        return start > 0 ? System.currentTimeMillis() - start : null;
    }

    // Get the actions on the call stack
    public static List<String> getStackInformation(IContext context) {
        List<String> callStack = new ArrayList<>();
        for (ICoreAction<?> action : context.getActionStack()) {
            String actionName = getActionName(action);
            if (actionName == null)
                continue;
            if (actionName.equalsIgnoreCase("SystemAdministration.LogMessage"))
                break;
            callStack.add(actionName);
        }
        return callStack;
    }

    // Write to the logs
    public static void pushToLogger(LogLevel level, String nodeName, String jsonContent) {
        ILogNode node = Core.getLogger(getNode(nodeName));
        if (level == null) {
            node.info(jsonContent);
            return;
        }
        switch (level) {
            case Trace:
                node.trace(jsonContent);
                break;
            case Debug:
                node.debug(jsonContent);
                break;
            case Warning:
                node.warn(jsonContent);
                break;
            case Error:
                node.error(jsonContent);
                break;
            case Critical:
                node.critical(jsonContent);
                break;
            case Info:
            default:
                node.info(jsonContent);
                break;
        }
    }

    // Get the log node name, default or provided by input
    private static String getNode(String nodeName) {
        return (nodeName == null || nodeName.isBlank()) ? DEFAULT_NODE : nodeName;
    }

    // Create a short, stable, non-reversible hash with SHA-256
    private static String sha256Short(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02x", hash[i]));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return null; // SHA-256 should always exist in JVM
        }
    }

    // Get the action name from the call stack by trying: name, action type, type
    // from the MetaInfo json
    public static String getActionName(ICoreAction<?> action) {
        try {
            String jsonStr = action.getMetaInfoJsonString();
            if (jsonStr != null) {
                JSONObject root = new JSONObject(jsonStr);
                
                // 1. by trying the name attribute in the root.name
		        String name = root.optString("name");
                if (name != null) {
                    return name;
                }
        
                // 2. by the action type in root.action.type
		        JSONObject rootAction = root.optJSONObject("action");
                if (rootAction != null) {
                    String actionType = rootAction.optString("type");
                    if (actionType != null) {
                        return actionType;
                    }
                }

                // 3. by the type in the root.type
                String rootType = root.optString("type");
                if (rootType != null) {
                    return rootType;
                }
            }
        }
        catch (Exception e) {
            // This method can be called often, we don't want to flood logs if things are wrong here 
        }
		// 4. return plain action name if the try failed
		return action.getActionName();
	}
}
