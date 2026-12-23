package com.otectus.immersivetanning.network;

import com.otectus.immersivetanning.network.packet.BenchOffersPacket;
import com.otectus.immersivetanning.network.packet.OperatorPosePacket;
import com.otectus.immersivetanning.network.packet.StationAckPacket;
import com.otectus.immersivetanning.network.packet.StationEffectPacket;
import com.otectus.immersivetanning.network.packet.StationFocusPacket;
import com.otectus.immersivetanning.network.packet.StationNoticePacket;
import com.otectus.immersivetanning.network.packet.StationStrokePacket;
import com.otectus.immersivetanning.network.packet.WorkResultPacket;

/** Client-side dispatch interface registered at client setup so common network code never references client classes. */
public interface ClientPayloadHandler {
    void focus(StationFocusPacket packet);
    void ack(StationAckPacket packet);
    void stroke(StationStrokePacket packet);
    void offers(BenchOffersPacket packet);
    void result(WorkResultPacket packet);
    void stationEffect(StationEffectPacket packet);
    void stationNotice(StationNoticePacket packet);
    void pose(OperatorPosePacket packet);
}
