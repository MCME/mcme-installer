/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package net.hypercubemc.iris_installer;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import java.awt.*;
import java.awt.event.ItemEvent;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.swing.*;

import net.fabricmc.installer.Main;
import net.fabricmc.installer.util.MetaHandler;
import net.fabricmc.installer.util.Reference;
import net.fabricmc.installer.util.Utils;
import org.json.JSONException;
import org.json.JSONObject;

/**
 *
 * @author ims
 */
@SuppressWarnings("serial")
public class NewInstaller extends JFrame {

    private static boolean dark = false;
    private boolean installAsMod;
    private String outdatedPlaceholder = "Warning: We have ended support for <version>.";
    private String snapshotPlaceholder = "Warning: <version> is a snapshot build and may";
    private String BASE_URL = "https://raw.githubusercontent.com/IrisShaders/Iris-Installer-Files/master/";
    private boolean finishedSuccessfulInstall;
    // Supported Minecraft versions, the first one is selected by default.
    // Each needs a matching MCME-Mods-<version>.zip in the "Mods" release.
    private static final String[] GAME_VERSIONS = {"26.2", "26.3", "26.4.1"};
    private String selectedVersion = GAME_VERSIONS[0];
    private final InstallerMeta INSTALLER_META;
    private Path customInstallDir;

    /**
     * Creates new form Installer
     */
    public NewInstaller() {
        super("MCME Installer");
        Main.LOADER_META = new MetaHandler(("v2/versions/loader"));

        try {
            Main.LOADER_META.load();
        } catch (IOException e) {
            System.out.println("Failed to fetch fabric version info from the server!");
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "The installer was unable to fetch fabric version info from the server, please check your internet connection and try again later.", "Please check your internet connection!", JOptionPane.ERROR_MESSAGE);
            throw new RuntimeException(e);
        }

        INSTALLER_META = new InstallerMeta(BASE_URL + "meta-new.json");

        try {
            INSTALLER_META.load();
        } catch (IOException e) {
            System.out.println("Failed to fetch installer metadata from the server!");
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "The installer was unable to fetch metadata from the server, please check your internet connection and try again later.", "Please check your internet connection!", JOptionPane.ERROR_MESSAGE);
            throw new RuntimeException(e);
        } catch (JSONException e) {
            System.out.println("Failed to fetch installer metadata from the server!");
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Installer metadata parsing failed, please contact the Iris support team via Discord! \nError: " + e, "Metadata Parsing Failed!", JOptionPane.ERROR_MESSAGE);
            throw new RuntimeException(e);
        }

        initComponents();

        // Change outdated version text color based on dark mode
        if (!dark) {
            Color newTextColor = new Color(154, 136, 63, 255);

            outdatedText1.setForeground(newTextColor);
            outdatedText2.setForeground(newTextColor);
        }


        // Set default dir (.minecraft)
        directoryName.setText(getDefaultInstallDir().toFile().getName());

        // Hide outdated version text
        outdatedText1.setVisible(false);
        outdatedText2.setVisible(false);
    }

    public Path getStorageDirectory() {
        return getAppDataDirectory().resolve(getStorageDirectoryName());
    }

    public Path getInstallDir() {
        return customInstallDir != null ? customInstallDir : getDefaultInstallDir();
    }

    public Path getAppDataDirectory() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            return new File(System.getenv("APPDATA")).toPath();
        } else if (os.contains("mac")) {
            return new File(System.getProperty("user.home") + "/Library/Application Support").toPath();
        } else if (os.contains("nux")) {
            return new File(System.getProperty("user.home")).toPath();
        } else {
            return new File(System.getProperty("user.dir")).toPath();
        }
    }

    public String getStorageDirectoryName() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("mac")) {
            return "iris-installer";
        } else {
            return ".iris-installer";
        }
    }

    private Path getDefaultInstallDir() {
        String os = System.getProperty("os.name").toLowerCase();

        if (os.contains("mac")) {
            return getAppDataDirectory().resolve("minecraft");
        } else {
            return getAppDataDirectory().resolve(".minecraft");
        }
    }

    public Path getVanillaGameDir() {
        String os = System.getProperty("os.name").toLowerCase();

        return os.contains("mac") ? getAppDataDirectory().resolve("minecraft") : getAppDataDirectory().resolve(".minecraft");
    }

    //marker
    public boolean installFromZip(File zip) {
        try {
            int BUFFER_SIZE = 2048; // Buffer Size
            try ( ZipInputStream zipIn = new ZipInputStream(new FileInputStream(zip))) {
                ZipEntry entry = zipIn.getNextEntry();
                // iterates over entries in the zip file
                if (!installAsMod) {
                    getInstallDir().resolve("iris-reserved/").toFile().mkdir();
                }

                while (entry != null) {
                    String entryName = entry.getName();

                    if (!installAsMod && entryName.startsWith("mods/")) {
                        entryName = entryName.replace("mods/", "iris-reserved/" + selectedVersion + "/");
                    }

                    File filePath = getInstallDir().resolve(entryName).toFile();
                    if (!entry.isDirectory()) {
                        try ( // if the entry is a file, extracts it
                                 BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(filePath))) {
                            byte[] bytesIn = new byte[BUFFER_SIZE];
                            int read = 0;
                            while ((read = zipIn.read(bytesIn)) != -1) {
                                bos.write(bytesIn, 0, read);
                            }
                        }
                    } else {
                        // if the entry is a directory, make the directory
                        filePath.mkdir();
                    }
                    zipIn.closeEntry();
                    entry = zipIn.getNextEntry();
                }
            }

            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    /** The Fabric mod ids of the jars in the zip's mods/ folder. */
    private static Set<String> modIdsInZip(File zip) {
        Set<String> ids = new HashSet<>();
        try (ZipInputStream zipIn = new ZipInputStream(new FileInputStream(zip))) {
            for (ZipEntry entry = zipIn.getNextEntry(); entry != null; entry = zipIn.getNextEntry()) {
                if (entry.getName().startsWith("mods/") && entry.getName().endsWith(".jar")) {
                    // not closed: that would close the zip around it
                    String id = modId(new ZipInputStream(zipIn));
                    if (id != null) {
                        ids.add(id);
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return ids;
    }

    /** The Fabric mod id of a jar, or null if it isn't a Fabric mod or can't be read. */
    private static String modIdOfJar(File jar) {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(jar))) {
            return modId(in);
        } catch (IOException e) {
            return null;
        }
    }

    private static String modId(ZipInputStream jar) throws IOException {
        for (ZipEntry entry = jar.getNextEntry(); entry != null; entry = jar.getNextEntry()) {
            if (entry.getName().equals("fabric.mod.json")) {
                ByteArrayOutputStream json = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int read; (read = jar.read(buffer)) != -1; ) {
                    json.write(buffer, 0, read);
                }
                try {
                    return new JSONObject(new String(json.toByteArray(), StandardCharsets.UTF_8)).optString("id", null);
                } catch (JSONException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {
        java.awt.GridBagConstraints gridBagConstraints;

        installType = new javax.swing.ButtonGroup();
        irisInstallerLabel = new javax.swing.JLabel();
        thankYouLabel = new javax.swing.JLabel();
        makeSureLabel = new javax.swing.JLabel();
        outdatedText1 = new javax.swing.JLabel();
        outdatedText2 = new javax.swing.JLabel();
        installationType = new javax.swing.JLabel();
        installationDirectory = new javax.swing.JLabel();
        installationTypesContainer = new javax.swing.JPanel();
        standaloneType = new javax.swing.JRadioButton();
        fabricType = new javax.swing.JRadioButton();
        gameVersionContainer = new javax.swing.JPanel();
        gameVersionLabel = new javax.swing.JLabel();
        gameVersionList = new javax.swing.JComboBox<>();
        directoryName = new javax.swing.JButton();
        progressBar = new javax.swing.JProgressBar();
        installButton = new javax.swing.JButton();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setIconImage(new ImageIcon(Objects.requireNonNull(Utils.class.getClassLoader().getResource("iris_profile_icon.png"))).getImage());
        setMaximumSize(new java.awt.Dimension(480, 510));
        setMinimumSize(new java.awt.Dimension(480, 510));
        setPreferredSize(new java.awt.Dimension(480, 510));
        setResizable(false);
        getContentPane().setLayout(new java.awt.GridBagLayout());

        irisInstallerLabel.setFont(irisInstallerLabel.getFont().deriveFont((float)36));
        irisInstallerLabel.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        irisInstallerLabel.setIcon(new javax.swing.ImageIcon(getClass().getResource("/iris_profile_icon.png"))); // NOI18N
        irisInstallerLabel.setText(" MCME-Installer");
        irisInstallerLabel.setMaximumSize(new java.awt.Dimension(350, 64));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new java.awt.Insets(50, 0, 20, 0); // Increase space above "MCME-Installer"
        getContentPane().add(irisInstallerLabel, gridBagConstraints);

        outdatedText1.setFont(outdatedText1.getFont().deriveFont((float)16));
        outdatedText1.setForeground(new java.awt.Color(255, 204, 0));
        outdatedText1.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        outdatedText1.setText("Warning: We have ended support for <version>.");
        outdatedText1.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        outdatedText1.setMaximumSize(new java.awt.Dimension(400, 21));
        outdatedText1.setMinimumSize(new java.awt.Dimension(310, 21));
        outdatedText1.setPreferredSize(new java.awt.Dimension(310, 21));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(6, 0, 0, 0);
        getContentPane().add(outdatedText1, gridBagConstraints);

        outdatedText2.setFont(outdatedText2.getFont().deriveFont((float)16));
        outdatedText2.setForeground(new java.awt.Color(255, 204, 0));
        outdatedText2.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        outdatedText2.setText("The Iris version you get will most likely be outdated.");
        outdatedText2.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        outdatedText2.setMaximumSize(new java.awt.Dimension(450, 21));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        getContentPane().add(outdatedText2, gridBagConstraints);

        installationType.setFont(installationType.getFont().deriveFont(installationType.getFont().getStyle() | java.awt.Font.BOLD, 16));
        installationType.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        installationType.setText(" Installation type:");
        installationType.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        installationType.setMaximumSize(new java.awt.Dimension(300, 24));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(3, 0, 0, 0);
        getContentPane().add(installationType, gridBagConstraints);

        installationDirectory.setFont(installationDirectory.getFont().deriveFont(installationDirectory.getFont().getStyle() | java.awt.Font.BOLD, 16));
        installationDirectory.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        installationDirectory.setText("Installation directory:");
        installationDirectory.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        installationDirectory.setMaximumSize(new java.awt.Dimension(300, 24));
        installationDirectory.setMinimumSize(new java.awt.Dimension(165, 24));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 8;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new java.awt.Insets(12, 0, 0, 0);
        getContentPane().add(installationDirectory, gridBagConstraints);

        installationTypesContainer.setLayout(new java.awt.BorderLayout(10, 0));

        installType.add(standaloneType);
        standaloneType.setFont(standaloneType.getFont().deriveFont((float)16));
        standaloneType.setSelected(true);
        standaloneType.setText("MCME Install");
        standaloneType.setToolTipText("This installs Iris and Sodium by itself, without any mods.");
        standaloneType.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                standaloneTypeMouseClicked(evt);
            }
        });
        installationTypesContainer.add(standaloneType, java.awt.BorderLayout.LINE_START);

        installType.add(fabricType);
        fabricType.setFont(fabricType.getFont().deriveFont((float)16));
        fabricType.setText("Fabric Install");
        fabricType.setToolTipText("This installs Iris and Sodium alongside an installation of Fabric.");
        fabricType.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                fabricTypeMouseClicked(evt);
            }
        });
        installationTypesContainer.add(fabricType, java.awt.BorderLayout.LINE_END);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 7;
        gridBagConstraints.insets = new java.awt.Insets(6, 0, 0, 0);
        getContentPane().add(installationTypesContainer, gridBagConstraints);

        gameVersionContainer.setLayout(new java.awt.BorderLayout(10, 0));

        gameVersionLabel.setFont(gameVersionLabel.getFont().deriveFont(gameVersionLabel.getFont().getStyle() | java.awt.Font.BOLD, 16));
        gameVersionLabel.setText("Minecraft version:");
        gameVersionContainer.add(gameVersionLabel, java.awt.BorderLayout.LINE_START);

        gameVersionList.setFont(gameVersionList.getFont().deriveFont((float)16));
        gameVersionList.setModel(new javax.swing.DefaultComboBoxModel<>(GAME_VERSIONS));
        gameVersionList.setSelectedItem(selectedVersion);
        gameVersionList.setToolTipText("The Minecraft version to install MCME and Fabric for.");
        gameVersionList.addItemListener(this::gameVersionListItemStateChanged);
        gameVersionContainer.add(gameVersionList, java.awt.BorderLayout.LINE_END);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.insets = new java.awt.Insets(6, 0, 0, 0);
        getContentPane().add(gameVersionContainer, gridBagConstraints);

        directoryName.setFont(directoryName.getFont().deriveFont((float)16));
        directoryName.setLabel("Directory Name");
        directoryName.setMaximumSize(new java.awt.Dimension(300, 36));
        directoryName.setMinimumSize(new java.awt.Dimension(300, 36));
        directoryName.setPreferredSize(new java.awt.Dimension(300, 36));
        directoryName.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                directoryNameMouseClicked(evt);
            }
        });
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 9;
        gridBagConstraints.insets = new java.awt.Insets(6, 0, 0, 0);
        getContentPane().add(directoryName, gridBagConstraints);

        progressBar.setFont(progressBar.getFont().deriveFont((float)16));
        progressBar.setAlignmentX(0.0F);
        progressBar.setAlignmentY(0.0F);
        progressBar.setMaximumSize(new java.awt.Dimension(380, 25));
        progressBar.setMinimumSize(new java.awt.Dimension(380, 25));
        progressBar.setPreferredSize(new java.awt.Dimension(380, 25));
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 10;
        gridBagConstraints.insets = new java.awt.Insets(40, 0, 0, 0);
        getContentPane().add(progressBar, gridBagConstraints);

        installButton.setFont(installButton.getFont().deriveFont((float) 14)); // Adjust font size as needed
        installButton.setText("Install");
        installButton.setMargin(new java.awt.Insets(5, 50, 5, 50)); // Adjust margins as needed
        installButton.setMaximumSize(new java.awt.Dimension(320, 35)); // Adjust height as needed
        installButton.setMinimumSize(new java.awt.Dimension(173, 35));
        installButton.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                installButtonMouseClicked(evt);
            }
        });
        installButton.putClientProperty( "JButton.buttonType", "roundRect" );
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 11;
        gridBagConstraints.gridheight = 1; // Reset gridheight to default
        gridBagConstraints.insets = new java.awt.Insets(12, 0, 0, 0);
        getContentPane().add(installButton, gridBagConstraints);

        thankYouLabel.setFont(thankYouLabel.getFont().deriveFont(thankYouLabel.getFont().getStyle() | Font.PLAIN, 11));
        thankYouLabel.setHorizontalAlignment(SwingConstants.RIGHT); // Set horizontal alignment to RIGHT
        thankYouLabel.setVerticalAlignment(SwingConstants.TOP); // Set vertical alignment to TOP
        thankYouLabel.setText("<html>Thank you IMS for providing this installer.</html>");
        thankYouLabel.setToolTipText("");
        thankYouLabel.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        thankYouLabel.setMaximumSize(new java.awt.Dimension(300, 48)); // Increase the height
        thankYouLabel.setMinimumSize(new java.awt.Dimension(168, 48)); // Increase the height
        thankYouLabel.setPreferredSize(new java.awt.Dimension(168, 48)); // Increase the height
        thankYouLabel.setRequestFocusEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 12;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0; // Set weighty to 0 to prevent expansion
        gridBagConstraints.anchor = java.awt.GridBagConstraints.SOUTHEAST;
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH; // Allow the label to fill both horizontally and vertically
        gridBagConstraints.insets = new java.awt.Insets(10, 0, 0, 20); // Adjust the bottom inset
        getContentPane().add(thankYouLabel, gridBagConstraints);


        makeSureLabel.setFont(makeSureLabel.getFont().deriveFont(makeSureLabel.getFont().getStyle() | Font.PLAIN, 14));
        makeSureLabel.setHorizontalAlignment(SwingConstants.CENTER);
        makeSureLabel.setVerticalAlignment(SwingConstants.TOP);
        makeSureLabel.setText("Please make sure that you have Minecraft and the launcher closed.");
        makeSureLabel.setToolTipText("");
        makeSureLabel.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        makeSureLabel.setMaximumSize(new java.awt.Dimension(400, 48)); // Adjust the size as needed
        makeSureLabel.setMinimumSize(new java.awt.Dimension(200, 48)); // Adjust the size as needed
        makeSureLabel.setPreferredSize(new java.awt.Dimension(200, 48)); // Adjust the size as needed
        makeSureLabel.setRequestFocusEnabled(false);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTH; // Align to the top
        gridBagConstraints.fill = java.awt.GridBagConstraints.BOTH;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 1, 0); // Decrease space between text and "Installation type"
        getContentPane().add(makeSureLabel, gridBagConstraints);

        pack();
        setLocationRelativeTo(null);
    }// </editor-fold>//GEN-END:initComponents

    private void directoryNameMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_directoryNameMouseClicked
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fileChooser.setFileHidingEnabled(false);

        int option = fileChooser.showOpenDialog(this);

        if (option == JFileChooser.APPROVE_OPTION) {
            File file = fileChooser.getSelectedFile();
            customInstallDir = file.toPath();
            directoryName.setText(file.getName());
        }
    }//GEN-LAST:event_directoryNameMouseClicked

    private void gameVersionListItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_gameVersionListItemStateChanged
        if (evt.getStateChange() == ItemEvent.SELECTED) {
            selectedVersion = (String) evt.getItem();
            // A new version means a new download, so reset the result of a previous install
            installButton.setText("Install");
            progressBar.setValue(0);
        }
    }//GEN-LAST:event_gameVersionListItemStateChanged

    private void standaloneTypeMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_standaloneTypeMouseClicked
        installAsMod = false;
    }//GEN-LAST:event_standaloneTypeMouseClicked

    private void fabricTypeMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_fabricTypeMouseClicked
        installAsMod = true;
    }//GEN-LAST:event_fabricTypeMouseClicked

    private void installButtonMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_installButtonMouseClicked
        String loaderName = installAsMod ? "fabric-loader" : "iris-fabric-loader";

        try {
            URL loaderVersionUrl = new URL("https://raw.githubusercontent.com/IrisShaders/Iris-Installer-Maven/master/latest-loader");
            String profileName = installAsMod ? "Fabric Loader " : "MCME for ";
            VanillaLauncherIntegration.Icon profileIcon = installAsMod ? VanillaLauncherIntegration.Icon.FABRIC : VanillaLauncherIntegration.Icon.IRIS;
            Path modsFolder0 = installAsMod ? getInstallDir().resolve("mods") : getInstallDir().resolve("iris-reserved").resolve(selectedVersion);

            String loaderVersion = Main.LOADER_META.getLatestVersion(false).getVersion();
            boolean success = VanillaLauncherIntegration.installToLauncher(this, getVanillaGameDir(), getInstallDir(), modsFolder0, profileName + selectedVersion, selectedVersion, loaderName, loaderVersion, profileIcon);
            if (!success) {
                System.out.println("Failed to install to launcher, canceling!");
                return;
            }
        } catch (IOException e) {
            System.out.println("Failed to install version and profile to vanilla launcher!");
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "Failed to install to vanilla launcher, please contact the Iris support team via Discord! \nError: " + e, "Failed to install to launcher", JOptionPane.ERROR_MESSAGE);
            return;
        }

        File storageDir = getStorageDirectory().toFile();
        if (!storageDir.exists() || !storageDir.isDirectory()) {
            storageDir.mkdir();
        }

        installButton.setText("Downloading...");
        //installButton.setMargin(new java.awt.Insets(10, 90, 10, 90));

        installButton.setEnabled(false);
        gameVersionList.setEnabled(false);
        progressBar.setForeground(new Color(76, 135, 200));
        progressBar.setValue(0);

        //String zipName = (betaSelection.isSelected() ? "Iris-Sodium-Beta" : "Iris-Sodium") + "-" + selectedVersion.name + ".zip";
        //String downloadURL = "https://github.com/IrisShaders/Iris-Installer-Files/releases/latest/download/" + zipName;
        String zipName = "MCME-Mods-" + selectedVersion + ".zip";
        // -Dmcme.modsUrl=file:///C:/path/to/zips/ tests zips before they're uploaded to the release
        String downloadURL = System.getProperty("mcme.modsUrl", "https://github.com/MCME/mcme-installer/releases/download/Mods/") + zipName;
        File saveLocation = getStorageDirectory().resolve(zipName).toFile();

        final Downloader downloader = new Downloader(downloadURL, saveLocation);
        downloader.addPropertyChangeListener(event -> {
            if ("progress".equals(event.getPropertyName())) {
                progressBar.setValue((Integer) event.getNewValue());
            } else if (event.getNewValue() == SwingWorker.StateValue.DONE) {
                gameVersionList.setEnabled(true);

                try {
                    downloader.get();
                } catch (InterruptedException | ExecutionException e) {
                    System.out.println("Failed to download zip!");
                    e.getCause().printStackTrace();

                    String msg = String.format("An error occurred while attempting to download the required files, please check your internet connection and try again! \nError: %s",
                            e.getCause().toString());
                    installButton.setEnabled(true);
                    installButton.setText("Download Failed!");
                    progressBar.setForeground(new Color(204, 0, 0));
                    progressBar.setValue(100);
                    JOptionPane.showMessageDialog(this,
                            msg, "Download Failed!", JOptionPane.ERROR_MESSAGE, null);
                    return;
                }

                installButton.setText("Download Complete!");

                boolean cancelled = false;

                File installDir = getInstallDir().toFile();
                if (!installDir.exists() || !installDir.isDirectory()) {
                    installDir.mkdir();
                }

                File modsFolder = installAsMod ? getInstallDir().resolve("mods").toFile() : getInstallDir().resolve("iris-reserved").resolve(selectedVersion).toFile();
                File[] modsFolderContents = modsFolder.listFiles();

                if (modsFolderContents != null) {
                    boolean isEmpty = modsFolderContents.length == 0;

                    if (installAsMod && modsFolder.exists() && modsFolder.isDirectory() && !isEmpty) {
                        int result = JOptionPane.showConfirmDialog(this, "An existing mods folder was found in the selected game directory. Do you want to update/install iris?", "Mods Folder Detected",
                                JOptionPane.YES_NO_OPTION,
                                JOptionPane.QUESTION_MESSAGE);
                        if (result != JOptionPane.YES_OPTION) {
                            cancelled = true;
                        }
                    }

                    if (!cancelled) {
                        boolean shownOptifineDialog = false;
                        boolean failedToRemoveOptifine = false;

                        for (File mod : modsFolderContents) {
                            if (mod.getName().toLowerCase().contains("optifine") || mod.getName().toLowerCase().contains("optifabric")) {
                                if (!shownOptifineDialog) {
                                    int result = JOptionPane.showOptionDialog(this, "Optifine was found in your mods folder, but Optifine is incompatible with Iris. Do you want to remove it, or cancel the installation?", "Optifine Detected",
                                            JOptionPane.DEFAULT_OPTION,
                                            JOptionPane.WARNING_MESSAGE, null, new String[]{"Yes", "Cancel"}, "Yes");

                                    shownOptifineDialog = true;
                                    if (result != JOptionPane.YES_OPTION) {
                                        cancelled = true;
                                        break;
                                    }
                                }

                                if (!mod.delete()) {
                                    failedToRemoveOptifine = true;
                                }
                            }
                        }

                        if (failedToRemoveOptifine) {
                            System.out.println("Failed to delete optifine from mods folder");
                            JOptionPane.showMessageDialog(this, "Failed to remove optifine from your mods folder, please make sure your game is closed and try again!", "Failed to remove optifine", JOptionPane.ERROR_MESSAGE);
                            cancelled = true;
                        }
                    }

                    if (!cancelled) {
                        // Remove the old versions of the modpack's mods: an update can rename a jar,
                        // and Fabric won't start with two copies of a mod. Only the jars with the
                        // zip's mod ids go, so the mods the player added themselves stay.
                        boolean failedToRemoveOldMods = false;
                        Set<String> modpackIds = modIdsInZip(saveLocation);

                        for (File mod : modsFolderContents) {
                            if (!mod.isFile() || !mod.getName().toLowerCase().endsWith(".jar")) {
                                continue;
                            }

                            if (modpackIds.contains(modIdOfJar(mod))) {
                                if (!mod.delete()) {
                                    failedToRemoveOldMods = true;
                                }
                            }
                        }

                        if (failedToRemoveOldMods) {
                            System.out.println("Failed to remove the old mods from the mods folder to update them!");
                            JOptionPane.showMessageDialog(this, "Failed to remove the old mods from your mods folder to update them, please make sure your game is closed and try again!", "Failed to prepare mods for update", JOptionPane.ERROR_MESSAGE);
                            cancelled = true;
                        }
                    }
                }

                if (cancelled) {
                    installButton.setEnabled(true);
                    return;
                }

                if (!modsFolder.exists() || !modsFolder.isDirectory()) {
                    modsFolder.mkdir();
                }

                boolean installSuccess = installFromZip(saveLocation);

                if (installSuccess) {
                    installButton.setText("Completed!");
                    //installButton.setMargin(new java.awt.Insets(10, 80, 10, 80));

                    progressBar.setForeground(new Color(39, 195, 75));
                    installButton.setEnabled(true);
                    finishedSuccessfulInstall = true;
                } else {
                    installButton.setText("Failed!");
                    progressBar.setForeground(new Color(204, 0, 0));
                    System.out.println("Failed to install to mods folder!");
                    JOptionPane.showMessageDialog(this, "Failed to install to mods folder, please make sure your game is closed and try again!", "Installation Failed!", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        downloader.execute();
    }//GEN-LAST:event_installButtonMouseClicked

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        dark = DarkModeDetector.isDarkMode();

        System.setProperty("apple.awt.application.appearance", "system");

        if (dark) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }

        System.out.println("Launching installer...");

        /* Create and display the form */
        java.awt.EventQueue.invokeLater(() -> new NewInstaller().setVisible(true));
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton directoryName;
    private javax.swing.JRadioButton fabricType;
    private javax.swing.JPanel gameVersionContainer;
    private javax.swing.JLabel gameVersionLabel;
    private javax.swing.JComboBox<String> gameVersionList;
    private javax.swing.JButton installButton;
    private javax.swing.ButtonGroup installType;
    private javax.swing.JLabel installationDirectory;
    private javax.swing.JLabel installationType;
    private javax.swing.JPanel installationTypesContainer;
    private javax.swing.JLabel irisInstallerLabel;
    private javax.swing.JLabel outdatedText1;
    private javax.swing.JLabel outdatedText2;
    private javax.swing.JProgressBar progressBar;
    private javax.swing.JRadioButton standaloneType;
    private javax.swing.JLabel thankYouLabel;
    private javax.swing.JLabel makeSureLabel;
    // End of variables declaration//GEN-END:variables
}
