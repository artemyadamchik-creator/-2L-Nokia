
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

public final class TwoLBrowser extends MIDlet
        implements CommandListener {

    private Display display;
    private Form home;
    private Form page;
    private TextField address;

    private String currentUrl = "";
    private String previousUrl = "";
    private boolean busy = false;

    private final Command openCommand =
        new Command("Open", Command.OK, 1);

    private final Command backCommand =
        new Command("Back", Command.BACK, 1);

    private final Command refreshCommand =
        new Command("Refresh", Command.SCREEN, 2);

    private final Command homeCommand =
        new Command("Home", Command.SCREEN, 3);

    private final Command exitCommand =
        new Command("Exit", Command.EXIT, 9);

    public void startApp() {
        display = Display.getDisplay(this);

        if (home == null) {
            home = new Form("2L Browser");

            address = new TextField(
                "Web address:",
                "http://example.com",
                180,
                TextField.URL
            );

            home.append("Welcome to 2L Browser");
            home.append(address);
            home.append("Lightweight Java ME browser.");

            home.addCommand(openCommand);
            home.addCommand(exitCommand);
            home.setCommandListener(this);
        }

        display.setCurrent(home);
    }

    public void pauseApp() {
    }

    public void destroyApp(boolean unconditional) {
    }

    public void commandAction(
        Command command,
        Displayable screen
    ) {
        if (command == exitCommand) {
            notifyDestroyed();

        } else if (command == openCommand) {
            openPage(address.getString());

        } else if (command == refreshCommand) {
            if (currentUrl.length() > 0) {
                openPage(currentUrl);
            }

        } else if (command == backCommand) {
            if (previousUrl.length() > 0) {
                String target = previousUrl;
                previousUrl = "";
                openPage(target);
            } else {
                display.setCurrent(home);
            }

        } else if (command == homeCommand) {
            display.setCurrent(home);
        }
    }

    private void openPage(final String value) {
        if (busy) {
            return;
        }

        String url = value == null ? "" : value.trim();

        if (url.length() == 0) {
            showError("Enter a web address");
            return;
        }

        if (url.indexOf("://") < 0) {
            url = "http://" + url;
        }

        if (!(url.startsWith("http://")
                || url.startsWith("https://"))) {
            showError("Only HTTP and HTTPS are supported");
            return;
        }

        busy = true;

        if (currentUrl.length() > 0
                && !currentUrl.equals(url)) {
            previousUrl = currentUrl;
        }

        currentUrl = url;
        address.setString(url);

        page = new Form("Loading...");
        page.append("Connecting to:");
        page.append(url);

        page.addCommand(backCommand);
        page.addCommand(refreshCommand);
        page.addCommand(homeCommand);
        page.addCommand(exitCommand);
        page.setCommandListener(this);

        display.setCurrent(page);

        final String requestUrl = url;

        Thread worker = new Thread(new Runnable() {
            public void run() {
                try {
                    String result = download(requestUrl);
                    showPage(requestUrl, result);

                } catch (Exception e) {
                    showError("Could not open page: "
                        + e.toString());

                } finally {
                    busy = false;
                }
            }
        });

        worker.start();
    }

    private String download(String url)
            throws IOException {

        HttpConnection connection = null;
        InputStream input = null;
        ByteArrayOutputStream output =
            new ByteArrayOutputStream();

        try {
            connection = (HttpConnection)
                Connector.open(url, Connector.READ, true);

            connection.setRequestMethod(
                HttpConnection.GET
            );

            connection.setRequestProperty(
                "User-Agent",
                "2L-Browser/0.1 JavaME"
            );

            connection.setRequestProperty(
                "Accept",
                "text/html,text/plain,*/*"
            );

            int status = connection.getResponseCode();

            if (status < 200 || status >= 400) {
                throw new IOException("HTTP " + status);
            }

            input = connection.openInputStream();

            byte[] buffer = new byte[512];
            int count;
            int total = 0;

            while ((count = input.read(buffer)) != -1
                    && total < 49152) {

                int allowed = count;

                if (total + count > 49152) {
                    allowed = 49152 - total;
                }

                output.write(buffer, 0, allowed);
                total += allowed;
            }

            String charset = connection.getEncoding();

            if (charset == null) {
                charset = "UTF-8";
            }

            return htmlToText(
                new String(output.toByteArray(), charset)
            );

        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }

            if (connection != null) {
                try {
                    connection.close();
                } catch (IOException ignored) {
                }
            }

            try {
                output.close();
            } catch (IOException ignored) {
            }
        }
    }

    private String htmlToText(String html) {
        StringBuffer text = new StringBuffer();

        boolean inTag = false;
        boolean space = false;

        for (int i = 0; i < html.length(); i++) {
            char c = html.charAt(i);

            if (c == '<') {
                inTag = true;
                space = true;

            } else if (c == '>') {
                inTag = false;

                if (text.length() > 0) {
                    text.append('\n');
                }

            } else if (!inTag) {

                if (c == '&') {
                    int end = html.indexOf(';', i);

                    if (end > i && end - i < 8) {
                        String entity =
                            html.substring(i + 1, end);

                        if ("amp".equals(entity)) {
                            text.append('&');

                        } else if ("lt".equals(entity)) {
                            text.append('<');

                        } else if ("gt".equals(entity)) {
                            text.append('>');

                        } else if ("quot".equals(entity)) {
                            text.append('"');

                        } else if ("nbsp".equals(entity)) {
                            text.append(' ');

                        } else {
                            text.append('&');
                            text.append(entity);
                            text.append(';');
                        }

                        i = end;
                        space = false;

                    } else {
                        text.append(c);
                    }

                } else if (c == '\r' || c == '\n'
                        || c == '\t' || c == ' ') {

                    if (!space) {
                        text.append(' ');
                    }

                    space = true;

                } else {
                    text.append(c);
                    space = false;
                }
            }
        }

        return text.toString().trim();
    }

    private void showPage(
        final String url,
        final String content
    ) {
        display.callSerially(new Runnable() {
            public void run() {
                page = new Form(url);

                page.append(new StringItem(
                    null,
                    content.length() == 0
                        ? "(No readable text)"
                        : content
                ));

                page.addCommand(backCommand);
                page.addCommand(refreshCommand);
                page.addCommand(homeCommand);
                page.addCommand(exitCommand);

                page.setCommandListener(
                    TwoLBrowser.this
                );

                display.setCurrent(page);
            }
        });
    }

    private void showError(final String message) {
        display.callSerially(new Runnable() {
            public void run() {
                Alert alert = new Alert(
                    "2L Browser",
                    message,
                    null,
                    AlertType.ERROR
                );

                alert.setTimeout(Alert.FOREVER);
                display.setCurrent(alert, home);
            }
        });
    }
}
