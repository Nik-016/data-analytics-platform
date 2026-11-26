package com.demo.data.service;

import com.demo.data.config.SftpProps;
import com.demo.data.exception.ApiException;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import org.springframework.stereotype.Service;

import java.nio.file.Path;

/**
 * Uploads a local file to the SFTP container (atmoz/sftp) using JSch.
 *
 * StrictHostKeyChecking is disabled because the container's host key changes
 * whenever its volume is recreated — fine for a local demo, not for prod.
 */
@Service
public class SftpService {

    private final SftpProps props;

    public SftpService(SftpProps props) {
        this.props = props;
    }

    public void upload(Path localFile, String remoteFileName) {
        JSch jsch = new JSch();
        Session session = null;
        ChannelSftp channel = null;
        try {
            session = jsch.getSession(props.user(), props.host(), props.port());
            session.setPassword(props.password());
            session.setConfig("StrictHostKeyChecking", "no");
            session.connect(15_000);

            channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(15_000);

            // make sure the upload dir exists, then cd into it
            try {
                channel.cd(props.uploadDir());
            } catch (SftpException e) {
                channel.mkdir(props.uploadDir());
                channel.cd(props.uploadDir());
            }

            channel.put(localFile.toString(), remoteFileName, ChannelSftp.OVERWRITE);
        } catch (JSchException | SftpException e) {
            throw new ApiException("SFTP upload failed: " + e.getMessage());
        } finally {
            if (channel != null && channel.isConnected()) {
                channel.disconnect();
            }
            if (session != null && session.isConnected()) {
                session.disconnect();
            }
        }
    }
}
