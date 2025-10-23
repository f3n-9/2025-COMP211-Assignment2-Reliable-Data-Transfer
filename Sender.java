/*************************************
 * Filename:  Sender.java
 *************************************/
import java.util.LinkedList;
import java.util.Random;

public class Sender extends NetworkHost

{
    /*
     * Predefined Constant (static member variables):
     *
     *   int MAXDATASIZE : the maximum size of the Message data and
     *                     Packet payload
     *
     *
     * Predefined Member Methods:
     *
     *  void startTimer(double increment):
     *       Starts a timer, which will expire in
     *       "increment" time units, causing the interrupt handler to be
     *       called.  You should only call this in the Sender class.
     *  void stopTimer():
     *       Stops the timer. You should only call this in the Sender class.
     *  void udtSend(Packet p)
     *       Puts the packet "p" into the network to arrive at other host
     *  void deliverData(String dataSent)
     *       Passes "dataSent" up to app layer. You should only call this in the 
     *       Receiver class.
     *  double getTime()
     *       Returns the current time in the simulator.  Might be useful for
     *       debugging.
     *  void printEventList()
     *       Prints the current event list to stdout.  Might be useful for
     *       debugging, but probably not.
     *
     *
     *  Predefined Classes:
     *
     *  Message: Used to encapsulate a message coming from app layer
     *    Constructor:
     *      Message(String inputData): 
     *          creates a new Message containing "inputData"
     *    Methods:
     *      boolean setData(String inputData):
     *          sets an existing Message's data to "inputData"
     *          returns true on success, false otherwise
     *      String getData():
     *          returns the data contained in the message
     *  Packet: Used to encapsulate a packet
     *    Constructors:
     *      Packet (Packet p):
     *          creates a new Packet, which is a copy of "p"
     *      Packet (int seq, int ack, int check, String newPayload)
     *          creates a new Packet with a sequence field of "seq", an
     *          ack field of "ack", a checksum field of "check", and a
     *          payload of "newPayload"
     *      Packet (int seq, int ack, int check)
     *          create a new Packet with a sequence field of "seq", an
     *          ack field of "ack", a checksum field of "check", and
     *          an empty payload
     *    Methods:
     *      boolean setSeqnum(int n)
     *          sets the Packet's sequence field to "n"
     *          returns true on success, false otherwise
     *      boolean setAcknum(int n)
     *          sets the Packet's ack field to "n"
     *          returns true on success, false otherwise
     *      boolean setChecksum(int n)
     *          sets the Packet's checksum to "n"
     *          returns true on success, false otherwise
     *      boolean setPayload(String newPayload)
     *          sets the Packet's payload to "newPayload"
     *          returns true on success, false otherwise
     *      int getSeqnum()
     *          returns the contents of the Packet's sequence field
     *      int getAcknum()
     *          returns the contents of the Packet's ack field
     *      int getChecksum()
     *          returns the checksum of the Packet
     *      String getPayload()
     *          returns the Packet's payload
     *
     */

    // Add any necessary class variables here. They can hold
    // state information for the sender.
    private int increment = 32;
    private Packet packet = null;

    private int sendbase = 0;
    private int windowSize = 3;
    private int nextseqnum = 0;
    private LinkedList<Packet> buffer = new LinkedList<>();
    private LinkedList<Message> pending = new LinkedList<>(); // 未分配序号的待发送消息（窗口满时入此队列）


    // Also add any necessary methods (e.g. for checksumming)
    public int checkSum (Packet packet) {
        byte[] bytes = packet.getPayload().getBytes();
        int sum = packet.getSeqnum() + packet.getAcknum();

        for (int i = 0; i < bytes.length; i+=2) {
            int byte1 = (bytes[i] & 0xFF) << 8;
            int byte2 = 0;
            if (bytes.length > i + 1) {
                byte2 = bytes[i + 1] & 0xFF;
                sum += byte1 + byte2;
            }

            if ((sum & 0xFFFF0000) != 0) { // 进位
                sum = (sum & 0xFFFF) + 1;
            }
        }

        sum = ~ sum & 0xFFFF;
        return sum;
    }

    // This is the constructor. Don't touch!!!
    public Sender(int entityName,
                       EventList events,
                       double pLoss,
                       double pCorrupt,
                       int trace,
                       Random random)
    {
        super(entityName, events, pLoss, pCorrupt, trace, random);
    }

    // This routine will be called whenever the app layer at the sender
    // has a message to send.  The job of your protocol is to ensure that
    // the data in such a message is delivered in-order, and correctly, to
    // the receiving application layer.
    protected void Output(Message message)
    {
        if (nextseqnum >= sendbase + windowSize) { // 窗口满，消息入pending
            pending.addLast(message);
            return;
        }

        if (sendbase == nextseqnum) { // 窗口空，启动定时器
            startTimer(increment);
        }

        packet = new Packet(nextseqnum, -1, 0, message.getData());
        packet.setChecksum(checkSum(packet));
        buffer.add(packet);
        udtSend(packet);
        nextseqnum++;

        // 补满窗口，发包
        while (nextseqnum < sendbase + windowSize && !pending.isEmpty()) {
            Message m = pending.removeFirst();
            Packet q = new Packet(nextseqnum, -1, 0, m.getData());
            q.setChecksum(checkSum(q));
            buffer.add(q);
            udtSend(q);
            nextseqnum++;
        }
    }
    
    // This routine will be called whenever a packet sent from the receiver 
    // (i.e. as a result of a udtSend() being done by a receiver procedure)
    // arrives at the sender.  "packet" is the (possibly corrupted) packet
    // sent from the receiver.
    protected void Input(Packet packet)
    {
        if (packet.getChecksum() != checkSum(packet)) { // 错包
            return;
        }
        int acknum = packet.getAcknum();
        if (acknum < sendbase - 1) { // 过时ack
            return;
        }

        int newBase = Math.max(sendbase, acknum + 1);
        if (newBase == sendbase) { // window不变
            return;
        }

        for (int i = 0; i < newBase - sendbase && !buffer.isEmpty(); i++) { // 滑动窗口
            buffer.removeFirst();
        }
        sendbase = newBase;

        // 补满窗口，发包
        while (nextseqnum < sendbase + windowSize && !pending.isEmpty()) {
            Message m = pending.removeFirst();
            Packet q = new Packet(nextseqnum, -1, 0, m.getData());
            q.setChecksum(checkSum(q));
            buffer.add(q);
            udtSend(q);
            nextseqnum++;
        }

        stopTimer();
        if (nextseqnum > sendbase) { // 继续发包
            startTimer(increment);
        }

    }
    
    // This routine will be called when the sender's timer expires (thus
    // generating a timer interrupt). You'll probably want to use this routine 
    // to control the retransmission of packets. See startTimer() and 
    // stopTimer(), above, for how the timer is started and stopped. 
    protected void TimerInterrupt()
    {
        for (int i = 0; i < nextseqnum - sendbase && i < buffer.size(); i++) { // 从sendbase到nextseqnum之间的重传
            udtSend(buffer.get(i));
        }
        startTimer(increment);
    }
    
    // This routine will be called once, before any of your other sender-side 
    // routines are called. It can be used to do any required
    // initialization (e.g. of member variables you add to control the state
    // of the sender).
    protected void Init()
    {
        // 测试代码
//        try {
//            String incProp = System.getProperty("sender.increment");
//            if (incProp != null) {
//                int v = Integer.parseInt(incProp.trim());
//                if (v > 0) {
//                    increment = v;
//                }
//            }
//        } catch (Exception ignored) { }
//
//        try {
//            String winProp = System.getProperty("sender.windowSize");
//            if (winProp != null) {
//                int v = Integer.parseInt(winProp.trim());
//                if (v > 0) {
//                    windowSize = v;
//                }
//            }
//        } catch (Exception ignored) { }
    }
}
