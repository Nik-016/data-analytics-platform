package com.demo.analytics.service;

import com.demo.analytics.config.SftpProps;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

/**
 * Minimal SFTP client (JSch) for the consumer: list the upload folder,
 * download a file, and move a file to the archive folder.
 *
 * Each method opens its own session/channel and closes it in finally — simple
 * and robust for a poller that runs every 30s.
 *
 * Paths are absolute within the atmoz/sftp chroot: "/upload/foo.xlsx".
 */
@Component
public class SftpClient {

    private static final Logger log = LoggerFactory.getLogger(SftpClient.class);

    private final SftpProps props;

    public SftpClient(SftpProps props) {
        this.props = props;
    }

    /** @return the .xlsx file names currently in the upload folder */
    public List<String> listXlsxFiles() {
        List<String> names = new ArrayList<>();
        ChannelSftp channel = connect();
        try {
            String dir = "/" + props.uploadDir();
            @SuppressWarnings("unchecked")
            Vector<ChannelSftp.LsEntry> entries = channel.ls(dir);
            for (ChannelSftp.LsEntry e : entries) {
                String n = e.getFilename();
                if (n.endsWith(".xlsx")) {
                    names.add(n);
                }
            }
        } catch (SftpException e) {
            log.warn("SFTP ls failed: {}", e.getMessage());
        } finally {
            disconnect(channel);
        }
        return names;
    }

    /** Download a remote file from the upload folder to a local path. */
    public void download(String remoteFileName, Path localPath) {
        ChannelSftp channel = connect();
        try {
            String remote = "/" + props.uploadDir() + "/" + remoteFileName;
            channel.get(remote, localPath.toString());
        } catch (SftpException e) {
            throw new IllegalStateException("SFTP download failed: " + e.getMessage(), e);
        } finally {
            disconnect(channel);
        }
    }

    /** Move a file from the upload folder to the archive folder (rename). */
    public void moveToArchive(String remoteFileName) {
        ChannelSftp channel = connect();
        try {
            String from = "/" + props.uploadDir() + "/" + remoteFileName;
            String archiveDir = "/" + props.archiveDir();
            // ensure archive dir exists
            try {
                channel.stat(archiveDir);
            } catch (SftpException notFound) {
                channel.mkdir(archiveDir);
            }
            String to = archiveDir + "/" + remoteFileName;
            channel.rename(from, to);
        } catch (SftpException e) {
            log.warn("SFTP move-to-archive failed for {}: {}", remoteFileName, e.getMessage());
        } finally {
            disconnect(channel);
        }
    }

    private ChannelSftp connect() {
        try {
            JSch jsch = new JSch();
            Session session = jsch.getSession(props.user(), props.host(), props.port());
            session.setPassword(props.password());
            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(15_000);
            ChannelSftp channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(15_000);
            return channel;
        } catch (JSchException e) {
            throw new IllegalStateException("SFTP connect failed: " + e.getMessage(), e);
        }
    }

    private void disconnect(ChannelSftp channel) {
        if (channel != null) {
            try {
                Session s = channel.getSession();
                if (channel.isConnected()) channel.disconnect();
                if (s != null && s.isConnected()) s.disconnect();
            } catch (JSchException ignored) {
                // best-effort cleanup
            }
        }
    }
}
