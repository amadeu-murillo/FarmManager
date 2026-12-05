package com.farmmanager.view;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FxmlIntegrityTest {

    private static final String[] FXML_FILES = {
        "/com/farmmanager/MainView.fxml",
        "/com/farmmanager/DashboardView.fxml",
        "/com/farmmanager/ContasView.fxml",
        "/com/farmmanager/FinanceiroView.fxml",
        "/com/farmmanager/SafrasView.fxml",
        "/com/farmmanager/EstoqueView.fxml",
        "/com/farmmanager/PatrimonioView.fxml",
        "/com/farmmanager/FuncionariosView.fxml",
        "/com/farmmanager/HistoricoSafrasView.fxml"
    };

    @Test
    void todosFxmlsSaoValidosEConectadosAosControllers() throws Exception {
        for (String fxmlPath : FXML_FILES) {
            URL url = getClass().getResource(fxmlPath);
            assertNotNull(url, "FXML não encontrado: " + fxmlPath);

            Document doc = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(new File(url.toURI()));
            Element root = doc.getDocumentElement();
            assertNotNull(root, "Elemento raiz nulo em: " + fxmlPath);

            String controllerName = root.getAttribute("fx:controller");
            assertFalse(controllerName == null || controllerName.isBlank(),
                "fx:controller ausente em: " + fxmlPath);

            Class<?> controllerClass = Class.forName(controllerName);
            Set<String> fields = collectFieldNames(controllerClass);
            Set<String> methods = collectMethodNames(controllerClass);

            inspectNode(root, fxmlPath, controllerName, fields, methods);
        }
    }

    private void inspectNode(Element el, String fxmlPath, String controllerName,
                             Set<String> fields, Set<String> methods) {
        if ("HBox".equals(el.getTagName())) {
            assertFalse(el.hasAttribute("wrap"),
                "HBox não possui atributo 'wrap' em JavaFX (" + fxmlPath + ")");
        }

        NamedNodeMap attrs = el.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node attr = attrs.item(i);
            String name = attr.getNodeName();
            String val = attr.getNodeValue();

            if ("fx:id".equals(name)) {
                assertTrue(fields.contains(val),
                    "fx:id '" + val + "' de " + fxmlPath + " não existe em " + controllerName);
            } else if (("onAction".equals(name) || "onMouseClicked".equals(name)) && val.startsWith("#")) {
                String methodName = val.substring(1);
                assertTrue(methods.contains(methodName),
                    "Handler '#" + methodName + "' de " + fxmlPath + " não existe em " + controllerName);
            }
        }

        NodeList children = el.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element childEl) {
                inspectNode(childEl, fxmlPath, controllerName, fields, methods);
            }
        }
    }

    private Set<String> collectFieldNames(Class<?> cls) {
        Set<String> names = new HashSet<>();
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                names.add(f.getName());
            }
        }
        return names;
    }

    private Set<String> collectMethodNames(Class<?> cls) {
        Set<String> names = new HashSet<>();
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                names.add(m.getName());
            }
        }
        return names;
    }
}
