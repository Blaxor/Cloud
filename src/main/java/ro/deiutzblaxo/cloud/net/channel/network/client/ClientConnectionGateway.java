package ro.deiutzblaxo.cloud.net.channel.network.client;

import lombok.Getter;
import lombok.Setter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ro.deiutzblaxo.cloud.net.channel.data.objects.PacketData;
import ro.deiutzblaxo.cloud.net.channel.network.common.CommunicationHelper;
import ro.deiutzblaxo.cloud.net.channel.network.exceptions.CallBackIdGenerationFailureException;
import ro.deiutzblaxo.cloud.net.channel.network.exceptions.DataHandlerException;
import ro.deiutzblaxo.cloud.net.channel.network.exceptions.InputConnectionException;
import ro.deiutzblaxo.cloud.threads.interfaces.CallBack;

import java.io.IOException;
import java.nio.channels.SocketChannel;
import java.util.concurrent.ConcurrentHashMap;

import static ro.deiutzblaxo.cloud.net.channel.network.common.CommunicationHelper.*;


/**
 * Handles the connection between the client and the server.
 * This class runs in a separate thread, continuously listening for incoming {@link PacketData}
 * and processing requests accordingly.
 */
public class ClientConnectionGateway extends Thread {

    private static final Logger logger = LogManager.getLogger(ClientConnectionGateway.class);
    private final ConcurrentHashMap<Integer, CallBack<PacketData>> callBackConcurrentHashMap = new ConcurrentHashMap<>();
    private final SocketChannel socketChannel;
    private boolean running;

    /**
     * Default 50, used retries on Random Number Generation in case the ID of the CallBack already exists.
     */
    @Getter
    @Setter
    private int maxCallBackIdGenerationRetries = 50;

    /**
     * Constructs a {@link ClientConnectionGateway} with the given socket channel.
     *
     * @param socketChannel The socket channel used for communication with the server.
     */
    public ClientConnectionGateway(SocketChannel socketChannel) {
        this.socketChannel = socketChannel;
        running = false;
    }


    /**
     * Continuously listens for incoming {@link PacketData} from the server,
     * processes them, and sends appropriate responses.
     * If the received packet contains a callback ID, it is handled accordingly.
     */
    @Override
    public void run() {
        logger.info("Started the connection.");
        running = true;
        while (running) {
            PacketData received;
            try {
                received = PacketData.readPacketData(socketChannel);
            } catch (Throwable e) {
                throw new InputConnectionException(e);
            }

            if (received.isEmpty())
                return;

            int callBackId = received.getHeader().getCallbackId();
            if (callBackId >= -1) {
                CallBack<PacketData> packetDataCallBack = null;
                synchronized (callBackConcurrentHashMap) {
                    if (callBackConcurrentHashMap.containsKey(callBackId)) {
                        packetDataCallBack = callBackConcurrentHashMap.remove(callBackId);
                    }
                }
                if(packetDataCallBack != null){
                    try {
                        packetDataCallBack.finished(received);
                    }catch (Exception e){
                        logger.error("Failed to run the callback for the packet with callbackID {} of the type {}",
                                callBackId ,packetDataCallBack.getClass().getName() , e);
                    }
                }
            }
            try {
                PacketData response = process(socketChannel, received);
                CommunicationHelper.send(socketChannel, response);
            } catch (DataHandlerException e) {
                logger.error("Error while handling the data",e);
            }
        }

    }

    /**
     * Sends a {@link PacketData} object to the connected server.
     *
     * @param packetData The complete data packet (header + body) to be sent.
     */
    public void makeRequest(PacketData packetData) {
        send(socketChannel, packetData);
    }

    /**
     * Sends a request to the server and associates it with a callback.
     * The callback is triggered when a response with a matching callback ID is received.
     *
     * @param packetData The packet data to be sent.
     * @param callBack   The callback function to be executed when a response is received.
     */
    public void makeRequestWithCallBack(PacketData packetData, CallBack<PacketData> callBack) {
        int callBackId = generateCallBackID();
        int generationCallBackIdTries = 0;
        synchronized (callBackConcurrentHashMap) {
            while (callBackConcurrentHashMap.containsKey(callBackId) && generationCallBackIdTries < maxCallBackIdGenerationRetries) {
                callBackId = generateCallBackID();
                generationCallBackIdTries++;
            }
            if (callBackConcurrentHashMap.containsKey(callBackId) && generationCallBackIdTries >= maxCallBackIdGenerationRetries) {
                throw new CallBackIdGenerationFailureException(String.format("Failed to generate the Call Back ID for the last call after %s retries",maxCallBackIdGenerationRetries));
            }
            packetData.getHeader().setCallbackId(callBackId);
            callBackConcurrentHashMap.put(callBackId, callBack);
            makeRequest(packetData);
        }
    }

    /**
     * Closes the socket connection to the server.
     */
    public void close() {
        try {
            running = false;
            socketChannel.close();

        } catch (IOException e) {
            throw new RuntimeException(e);
        }

    }
}
