---@meta

---The speaker peripheral allows your computer to play notes and other sounds.
---@class SpeakerPeripheral: IPeripheral
---@field type "speaker"
local SpeakerPeripheral = {}

---Plays a note block note through the speaker.
---@param instrument string
---@param volume? number
---@param pitch? number
---@return boolean
---@return string|nil
function SpeakerPeripheral:playNote(instrument, volume, pitch) end

---Plays a Minecraft sound through the speaker.
---@param name string
---@param volume? number
---@param pitch? number
---@return boolean
---@return string|nil
function SpeakerPeripheral:playSound(name, volume, pitch) end

---Attempt to stream some audio data to the speaker.
---@param audio any
---@param volume? number
---@return boolean
---@return string|nil
function SpeakerPeripheral:playAudio(audio, volume) end

---Stop all audio being played by this speaker.
function SpeakerPeripheral:stop() end
