package com.olgun.pcyakinlik;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.w3c.dom.Element;

public final class DistancePolicyTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError("DistancePolicy check failed");}
    public static void main(String[] args) throws Exception {
        check(DistancePolicy.target(1)==1 && DistancePolicy.target(3)==3 && DistancePolicy.target(5)==5);
        check(DistancePolicy.target(9)==1);
        check(DistancePolicy.earlier(-10)==-8);
        check(DistancePolicy.later(-10)==-12);
        check(DistancePolicy.earlier(-2)==-2);
        check(DistancePolicy.later(-30)==-30);
        check(DistancePolicy.clamp(999)==-2 && DistancePolicy.clamp(-999)==-30);
        String xml=DistancePolicy.xml(-12);
        Element root=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
            new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getDocumentElement();
        check(root.getTagName().equals("rule") && root.getAttribute("schemaVersion").equals("1.0"));
        Element signal=(Element)root.getElementsByTagName("signal").item(0);
        check(signal.getAttribute("type").equals("bluetooth"));
        check(signal.getAttribute("scenario").equals("Dynamic Lock"));
        check(signal.getAttribute("classOfDevice").equals("512"));
        check(signal.getAttribute("rssiMin").equals("-10"));
        check(signal.getAttribute("rssiMaxDelta").equals("-12"));
        System.out.println("DistancePolicy tests passed");
    }
}
