package dev.peanuts.app;

import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

final class TrailProgress {
    static final String[] keys = {
        "FirstTower_Activated",
        "FirstTower_Finish",
        "FindDungeon_Activated",
        "FindDungeon_Finish",
        "IsGet_PlayerStole2",
        "Clear_Dungeon038",
        "Clear_Dungeon041",
        "Clear_Dungeon009",
        "Clear_Dungeon065",
        "IsGet_Armor_044_Upper",
        "IsGet_Obj_IceMaker",
        "IsGet_Obj_StopTimer",
        "IsGet_Obj_RemoteBomb",
        "IsGet_Obj_Magnetglove"
    };
    static final int SIZE = 1027248;

    static int step(int b) {
        if ((b & 24) != 0) return 9;
        if ((b & 480) == 480) return 8;
        if ((b & 8192) != 0 && (b & 32) == 0) return 3;
        if ((b & 4096) != 0 && (b & 64) == 0) return 4;
        if ((b & 2048) != 0 && (b & 128) == 0) return 5;
        if ((b & 1024) != 0 && (b & 256) == 0) return 7;
        if ((b & 480) == 0 && (b & 4) == 0) return (b & 2) != 0 ? 2 : b & 1;
        if ((b & 32) == 0) return 3;
        if ((b & 64) == 0) return 4;
        if ((b & 128) == 0) return 5;
        return (b & 512) != 0 ? 7 : 6;
    }

    static int decode(byte[] data) {
        if (data.length != SIZE) return -1;
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.getInt(0) != 0x4730) return -1;
        int[] hash = new int[keys.length];
        for (int i = 0; i < keys.length; i++) {
            CRC32 crc = new CRC32();
            crc.update(keys[i].getBytes(StandardCharsets.US_ASCII));
            hash[i] = (int) crc.getValue();
        }
        int b = 0, seen = 0;
        for (int k = 12; k + 8 <= data.length; k += 8) {
            int h = buf.getInt(k);
            for (int i = 0; i < hash.length; i++)
                if (h == hash[i]) {
                    int x = buf.getInt(k + 4);
                    if (x < 0 || x > 1 || (seen & (1 << i)) != 0) return -1;
                    seen |= 1 << i;
                    b |= x << i;
                    break;
                }
        }
        return seen == (1 << keys.length) - 1 ? step(b) : -1;
    }
}
